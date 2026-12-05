package app.geluidsbibliotheek

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import kotlinx.coroutines.launch

/** Receives wavo://spotify-callback after the Spotify login in the browser, then goes back to the app. */
class SpotifyCallbackActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val container = (application as GeluidsApp).container
        val data = intent.data
        val app = applicationContext
        if (data != null) {
            container.scope.launch {
                val ok = container.spotify.finishLogin(data)
                Toast.makeText(app, if (ok) R.string.spotify_connected_toast else R.string.spotify_login_failed, Toast.LENGTH_LONG).show()
            }
        }
        startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP))
        finish()
    }
}
