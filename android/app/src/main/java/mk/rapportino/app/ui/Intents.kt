package mk.rapportino.app.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri

/** Opens the phone's maps app at an address. */
fun openMap(context: Context, address: String) =
    start(context, Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(address))))

/** Opens the dialer; it only dials when the user presses call there. */
fun openDialer(context: Context, phone: String?) =
    start(context, Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + phone.orEmpty())))

private fun start(context: Context, intent: Intent) {
    try {
        context.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        // No maps or dialer app on this phone: nothing to open.
    }
}
