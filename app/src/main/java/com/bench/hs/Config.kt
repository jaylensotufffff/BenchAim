package com.bench.hs

object Config {
    // Values the user edits in the app. All uncalibrated defaults.
    @Volatile var targetRgb = 0xFF0000   // GUESS: pure red, read the real colour from a screenshot
    @Volatile var tol = 40               // max per-channel difference
    @Volatile var sens = 0.55f           // uncalibrated: fraction of pixel error applied per swipe
    @Volatile var aimOn = true
    @Volatile var espOn = true

    const val CAPTURE_DIV = 4            // capture at 1/4 size for speed
    const val LOOP_MS = 160L             // about 6 Hz
    const val DILATE_ITER = 2
    const val MIN_BLOB_CELLS = 6
    const val MAX_MASK_FRAC = 0.18f      // more matching cells than this = colour is wrong, skip frame
    const val MAX_BOX_FRAC = 0.6f
    const val AIM_Y_FRAC = 0.30f         // 0 = top of box, 1 = bottom
    const val MAX_STEP_PX = 220
    const val DEADZONE_PX = 6
    const val ORIGIN_X = 0.75f           // where the drag starts, fraction of the screen
    const val ORIGIN_Y = 0.50f
    const val SWIPE_MS = 90L
}
