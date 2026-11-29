package com.amala.app.audio

import android.media.projection.MediaProjection

/** In-memory handoff of the user-approved projection to the foreground service. */
object ProjectionHolder {
    @Volatile
    var projection: MediaProjection? = null
}
