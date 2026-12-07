package com.example.util

import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner

/**
 * Holds the app's ViewModel outside the Activity. While the driver is on the line the process is kept
 * alive by [DriverOnlineService], so the order feed, navigation and the car's position keep working
 * even after the app is swiped away from the recent apps.
 */
object AppViewModelOwner : ViewModelStoreOwner {
    override val viewModelStore = ViewModelStore()
}
