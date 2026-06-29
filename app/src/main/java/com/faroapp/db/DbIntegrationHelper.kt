package com.faroapp.db

import android.content.Context
import androidx.lifecycle.LifecycleCoroutineScope
import com.faroapp.bridge.BridgeDetector
import com.faroapp.bridge.SyncUploader

/**
 * Helper for integrating DB/BRIDGE modules with the rest of the app.
 *
 * Initialization in MainActivity.onCreate():
 *   val dbHelper = DbIntegrationHelper.initialize(context, lifecycleScope)
 *   val dao = dbHelper.personDao
 *   val syncUploader = dbHelper.syncUploader
 *   val bridgeDetector = dbHelper.bridgeDetector
 */
object DbIntegrationHelper {
    private var instance: DbIntegrationHelper? = null

    data class Components(
        val database: FaroDatabase,
        val personDao: PersonDao,
        val bridgeDetector: BridgeDetector,
        val syncUploader: SyncUploader,
        val cleanupScheduler: RecordCleanupScheduler
    )

    fun initialize(
        context: Context,
        lifecycleScope: LifecycleCoroutineScope
    ): Components {
        val database = FaroDatabase.getInstance(context)
        val personDao = database.personDao()
        val bridgeDetector = BridgeDetector(context)
        val syncUploader = SyncUploader(personDao, bridgeDetector, lifecycleScope)
        val cleanupScheduler = RecordCleanupScheduler(context)

        // Start cleanup scheduler
        cleanupScheduler.scheduleCleanup(personDao)

        return Components(
            database = database,
            personDao = personDao,
            bridgeDetector = bridgeDetector,
            syncUploader = syncUploader,
            cleanupScheduler = cleanupScheduler
        )
    }
}
