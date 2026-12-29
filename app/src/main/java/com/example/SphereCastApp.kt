package com.example

import android.app.Application
import com.example.data.SphereCastDatabase
import com.example.data.SphereCastPreferences
import com.example.data.SphereCastRepository
import com.example.firebase.CloudSyncRepository
import com.example.firebase.GoogleAuthManager
import com.example.media.SphereMp4Recorder
import com.example.network.LanCameraDiscovery
import com.example.network.OmniFlowRelayClient
import com.example.network.OscCameraClient
import com.example.security.SFrameCryptoEngine

class SphereCastApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}

class AppContainer(val application: Application) {
    private val database = SphereCastDatabase.getInstance(application)
    val repository = SphereCastRepository(application, database.dao())
    val preferences = SphereCastPreferences(application)
    val cameraClient = OscCameraClient()
    val lanDiscovery = LanCameraDiscovery(application)
    val cryptoEngine = SFrameCryptoEngine()
    val mp4Recorder = SphereMp4Recorder(application)
    val relayClient = OmniFlowRelayClient(cryptoEngine)
    val authManager = GoogleAuthManager(application)
    val cloudSyncRepository = CloudSyncRepository(application)
}
