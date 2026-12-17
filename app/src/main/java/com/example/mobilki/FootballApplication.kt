package com.example.mobilki

import android.app.Application
import com.example.mobilki.di.AppContainer

class FootballApplication : Application() {
    val container by lazy { AppContainer(this) }
}
