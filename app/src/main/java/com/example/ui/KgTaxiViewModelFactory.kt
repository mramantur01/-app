package com.example.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.example.data.firebase.AiRouteAssistant
import com.example.data.firebase.FirestoreSyncRepository
import com.example.data.firebase.RideRepository
import com.example.data.local.AppPreferencesStore
import com.example.data.local.KgTaxiDatabase
import com.example.data.local.getInstance
import com.example.util.AndroidPhoneJobs

class KgTaxiViewModelFactory(private val context: Context) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        val appCtx = context.applicationContext
        val db = KgTaxiDatabase.getInstance(appCtx)
        val firestoreRepo = FirestoreSyncRepository(appCtx)
        val aiAssistant = AiRouteAssistant()
        val prefsStore = AppPreferencesStore(appCtx)
        return KgTaxiViewModel(appCtx, AndroidPhoneJobs(appCtx), db.dao(), firestoreRepo, aiAssistant, prefsStore, RideRepository(appCtx)) as T
    }
}
