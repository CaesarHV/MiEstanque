package com.example.miestanque

import android.app.Application
import com.example.miestanque.repository.EstanqueFirebaseRepository
import com.google.firebase.database.FirebaseDatabase

class MiEstanqueApplication : Application() {
    internal lateinit var datosEstanque: EstanqueFirebaseRepository
        private set

    override fun onCreate() {
        super.onCreate()
        val base = FirebaseDatabase.getInstance(EstanqueFirebaseRepository.URL_BASE)
        base.setPersistenceEnabled(true)
        datosEstanque = EstanqueFirebaseRepository(this, base)
    }
}
