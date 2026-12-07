package com.neteinstein.donaclone.di

import com.neteinstein.donaclone.MainActivityViewModel
import com.neteinstein.donaclone.core.common.Clock
import com.neteinstein.donaclone.core.common.DefaultClock
import org.koin.androidx.viewmodel.dsl.viewModelOf
import org.koin.dsl.module

val appModule =
    module {
        viewModelOf(::MainActivityViewModel)
        single<Clock> { DefaultClock() }
    }
