package com.example

import android.app.Application
import com.example.data.AppRepository
import org.osmdroid.config.Configuration
import java.io.File

class SehirRehberiApp : Application() {

    override fun onCreate() {
        super.onCreate()
        AppRepository.init(this)

        // Configure OSMDroid tile cache strictly inside app-private cacheDir (no storage permissions needed)
        val osmConfig = Configuration.getInstance()
        osmConfig.userAgentValue = packageName
        val osmBase = File(cacheDir, "osmdroid")
        val tileCache = File(osmBase, "tiles")
        osmBase.mkdirs()
        tileCache.mkdirs()
        osmConfig.osmdroidBasePath = osmBase
        osmConfig.osmdroidTileCache = tileCache
    }
}
