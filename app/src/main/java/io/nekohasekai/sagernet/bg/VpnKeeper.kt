package app.rawline.mobile.bg

import android.app.Service
import android.content.Context
import android.content.Intent
import app.rawline.mobile.SagerNet
import app.rawline.mobile.ktx.Logs

/**
 * Brings the VPN back when Android kills the app for memory, the kill switch included. VpnService cannot be sticky
 * itself: its tunnel goes down first, the system then drops its own binding to the dead service and no longer
 * restarts it. This one runs beside it from the connection to the stop, and its restart starts the VPN again.
 */
class VpnKeeper : Service() {

    override fun onBind(intent: Intent?) = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Only a restart by the system comes without an intent.
        if (intent == null) {
            Logs.i("the VPN process was killed: connecting again")
            try {
                SagerNet.startService()
            } catch (e: Exception) {
                Logs.w("cannot restart the VPN", e)
            }
        }
        return START_STICKY
    }

    companion object {
        fun start(context: Context) {
            try {
                context.startService(Intent(context, VpnKeeper::class.java))
            } catch (e: Exception) {
                Logs.w(e)
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, VpnKeeper::class.java))
        }
    }
}
