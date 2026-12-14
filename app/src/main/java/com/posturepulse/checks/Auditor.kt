package com.posturepulse.checks

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Runs every check on-device. Nothing leaves the phone. */
class Auditor(private val ctx: Context) {
    suspend fun run(): Report = withContext(Dispatchers.Default) {
        val findings = DeviceChecks(ctx).all() + AppChecks(ctx).all() + ManualChecks.all()
        Scoring.report(findings)
    }
}
