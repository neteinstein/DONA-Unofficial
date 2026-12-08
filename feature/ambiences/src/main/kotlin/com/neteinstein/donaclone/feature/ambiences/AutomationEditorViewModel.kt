package com.neteinstein.donaclone.feature.ambiences

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.neteinstein.donaclone.core.common.DonaResult
import com.neteinstein.donaclone.core.domain.usecase.DeleteAutomationUseCase
import com.neteinstein.donaclone.core.domain.usecase.GetAmbiencesUseCase
import com.neteinstein.donaclone.core.domain.usecase.GetAutomationDetailUseCase
import com.neteinstein.donaclone.core.domain.usecase.GetDevicesUseCase
import com.neteinstein.donaclone.core.domain.usecase.GetRoomsUseCase
import com.neteinstein.donaclone.core.domain.usecase.ObserveAutomationIconsUseCase
import com.neteinstein.donaclone.core.domain.usecase.SaveAutomationUseCase
import com.neteinstein.donaclone.core.domain.usecase.SetAutomationIconUseCase
import com.neteinstein.donaclone.core.model.AutomationIcon
import com.neteinstein.donaclone.core.model.AutomationRef
import com.neteinstein.donaclone.core.model.Device
import com.neteinstein.donaclone.core.model.Division
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AutomationEditorUiState(
    val isLoading: Boolean = true,
    val errorMessage: String? = null,
    /** True when this screen was opened (via a long press on an existing scene) to view/edit it,
     * rather than to create a new one. */
    val isEditing: Boolean = false,
    val isSaving: Boolean = false,
    val isDeleting: Boolean = false,
    val name: String = "",
    /** The icon the user picked for this scenario; null shows the default. Kept on the phone,
     * not on the hub, and written when the scenario is saved. */
    val icon: AutomationIcon? = null,
    val enabled: Boolean = false,
    val rooms: List<Division> = emptyList(),
    val devices: List<Device> = emptyList(),
    val entriesBySection: Map<AutomationSection, List<AutomationEntryDraft>> =
        AutomationSection.entries.associateWith { emptyList() },
    /** Hub ids of entries that were read back off this scenario and have since been removed by the
     * user — [toAutomationDraft] turns these into the `delete trigger`/`condition`/`action` calls
     * [SaveAutomationUseCase] issues before it creates anything new. */
    val removedHubIdsBySection: Map<AutomationSection, List<Int>> =
        AutomationSection.entries.associateWith { emptyList() },
    /** The section whose "Configure ..." sub-screen is currently shown, or null for the main
     * editor. Only one editing surface is ever open at once. */
    val editingSection: AutomationSection? = null,
    /** Set after a save/delete attempt. Surfaced as a dialog rather than silently pretending the
     * scenario was written to (or removed from) the hub. */
    val saveMessage: String? = null,
    /** True once [saveMessage] describes a *successful* save or delete — the screen should close
     * after the user dismisses that message rather than leaving them on stale state. */
    val closeAfterMessage: Boolean = false,
) {
    /** A scenario needs a name and at least one trigger before it makes sense on the hub. An
     * existing one being edited has its triggers read back off the hub by [refresh], so the same
     * rule applies either way. */
    val canSave: Boolean
        get() =
            !isSaving && !isDeleting &&
                name.isNotBlank() && entriesBySection[AutomationSection.TRIGGERS]?.isNotEmpty() == true

    val canDelete: Boolean
        get() = isEditing && !isSaving && !isDeleting
}

/**
 * Backs both the "create a new automation" and "view/edit an existing automation" screens
 * ([AutomationEditorScreen]) — the latter is reached by long-pressing a scene on [AmbiencesScreen].
 * When [ambienceId] is non-null, [refresh] looks the scene up (there is no single-scene hub
 * endpoint), seeds the name/enabled fields from it, and reads its triggers/conditions/actions back
 * via [getAutomationDetail] so the four sections show what the scenario is actually made of. New
 * entries the user adds are mapped onto the hub's trigger/condition/action wire schema by [save]
 * (`docs/PROTOCOL.md` §11.6); entries that came from the hub keep their id and are left untouched
 * unless removed, in which case [save] deletes them.
 */
class AutomationEditorViewModel(
    private val ambienceId: Int?,
    private val getRooms: GetRoomsUseCase,
    private val getDevices: GetDevicesUseCase,
    private val getAmbiences: GetAmbiencesUseCase,
    private val getAutomationDetail: GetAutomationDetailUseCase,
    private val saveAutomation: SaveAutomationUseCase,
    private val deleteAutomation: DeleteAutomationUseCase,
    private val observeAutomationIcons: ObserveAutomationIconsUseCase,
    private val setAutomationIcon: SetAutomationIconUseCase,
) : ViewModel() {
    private val _uiState = MutableStateFlow(AutomationEditorUiState(isEditing = ambienceId != null))
    val uiState: StateFlow<AutomationEditorUiState> = _uiState.asStateFlow()

    private var nextEntryId = 0L

    // Set once the user picks an icon, so the stored one loading late can't overwrite the pick.
    private var iconPicked = false

    init {
        refresh()
        if (ambienceId != null) {
            viewModelScope.launch {
                val stored = observeAutomationIcons().first()[AutomationRef.HubScene(ambienceId)]
                if (!iconPicked) _uiState.update { it.copy(icon = stored) }
            }
        }
    }

    fun refresh() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            val roomsResult = getRooms()
            val devicesResult = getDevices()
            val ambiencesResult = if (ambienceId != null) getAmbiences() else null
            val ambience = (ambiencesResult as? DonaResult.Success)?.data?.firstOrNull { it.id == ambienceId }
            val devices = (devicesResult as? DonaResult.Success)?.data.orEmpty()
            // Only worth reading the sub-objects once the devices they point at are in hand —
            // without them every chip would render as "No device selected".
            val detailResult = if (ambienceId != null && devicesResult is DonaResult.Success) getAutomationDetail(ambienceId) else null
            val entries = (detailResult as? DonaResult.Success)?.data?.toEntriesBySection(devices) { nextEntryId++ }
            _uiState.update { state ->
                val failure =
                    (roomsResult as? DonaResult.Error)?.failure
                        ?: (devicesResult as? DonaResult.Error)?.failure
                        ?: (ambiencesResult as? DonaResult.Error)?.failure
                        ?: (detailResult as? DonaResult.Error)?.failure
                state.copy(
                    isLoading = false,
                    rooms = (roomsResult as? DonaResult.Success)?.data ?: state.rooms,
                    devices = (devicesResult as? DonaResult.Success)?.data ?: state.devices,
                    name = ambience?.name ?: state.name,
                    enabled = ambience?.enabled ?: state.enabled,
                    entriesBySection = entries ?: state.entriesBySection,
                    removedHubIdsBySection =
                        if (entries != null) {
                            AutomationSection.entries.associateWith { emptyList() }
                        } else {
                            state.removedHubIdsBySection
                        },
                    errorMessage = failure?.message,
                )
            }
        }
    }

    fun onNameChange(name: String) = _uiState.update { it.copy(name = name) }

    fun onEnabledChange(enabled: Boolean) = _uiState.update { it.copy(enabled = enabled) }

    fun onIconChange(icon: AutomationIcon?) {
        iconPicked = true
        _uiState.update { it.copy(icon = icon) }
    }

    fun startAdding(section: AutomationSection) = _uiState.update { it.copy(editingSection = section) }

    fun cancelAdding() = _uiState.update { it.copy(editingSection = null) }

    fun addEntry(
        section: AutomationSection,
        entry: AutomationEntryDraft,
    ) {
        _uiState.update { state ->
            val updated = state.entriesBySection[section].orEmpty() + entry.copy(id = nextEntryId++)
            state.copy(entriesBySection = state.entriesBySection + (section to updated), editingSection = null)
        }
    }

    /**
     * Removing a non-last [AutomationSection.ACTIONS] entry truncates the chain from that point
     * on — there's no observed "delete the middle link, reconnect the chain" support on the real
     * hub (§11.6), so this client-side draft mirrors that instead of pretending a gap-free chain
     * is possible. [AutomationEditorScreen] confirms this with the user before calling it.
     */
    fun removeEntry(
        section: AutomationSection,
        entryId: Long,
    ) {
        _uiState.update { state ->
            val current = state.entriesBySection[section].orEmpty()
            val updated =
                if (section == AutomationSection.ACTIONS) {
                    val index = current.indexOfFirst { it.id == entryId }
                    if (index == -1) current else current.take(index)
                } else {
                    current.filterNot { it.id == entryId }
                }
            val droppedHubIds = (current - updated.toSet()).mapNotNull { it.hubId }
            state.copy(
                entriesBySection = state.entriesBySection + (section to updated),
                removedHubIdsBySection =
                    state.removedHubIdsBySection +
                        (section to state.removedHubIdsBySection[section].orEmpty() + droppedHubIds),
            )
        }
    }

    /** True when removing this entry would also drop later entries from the chain — used by
     * [AutomationEditorScreen] to decide whether a removal needs confirmation. */
    fun removingTruncatesChain(
        section: AutomationSection,
        entryId: Long,
    ): Boolean {
        if (section != AutomationSection.ACTIONS) return false
        val entries = _uiState.value.entriesBySection[section].orEmpty()
        val index = entries.indexOfFirst { it.id == entryId }
        return index != -1 && index != entries.lastIndex
    }

    fun save() {
        val state = _uiState.value
        val draft = state.toAutomationDraft()
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true) }
            when (val result = saveAutomation(ambienceId, draft)) {
                is DonaResult.Success -> {
                    setAutomationIcon(AutomationRef.HubScene(result.data), state.icon)
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            saveMessage = if (state.isEditing) "Automation updated." else "Automation saved.",
                            closeAfterMessage = true,
                        )
                    }
                }
                is DonaResult.Error ->
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            saveMessage = "Couldn't save this automation: ${result.failure.message ?: "unknown error"}",
                        )
                    }
            }
        }
    }

    fun delete() {
        val id = ambienceId ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isDeleting = true) }
            when (val result = deleteAutomation(id)) {
                is DonaResult.Success -> {
                    setAutomationIcon(AutomationRef.HubScene(id), null)
                    _uiState.update {
                        it.copy(isDeleting = false, saveMessage = "Automation deleted.", closeAfterMessage = true)
                    }
                }
                is DonaResult.Error ->
                    _uiState.update {
                        it.copy(
                            isDeleting = false,
                            saveMessage = "Couldn't delete this automation: ${result.failure.message ?: "unknown error"}",
                        )
                    }
            }
        }
    }

    fun consumeSaveMessage() = _uiState.update { it.copy(saveMessage = null, closeAfterMessage = false) }
}
