package com.usagemonitor.update

import com.usagemonitor.domain.entity.SETUP_LAUNCH_REFUSED_REASON

/**
 * Grava o recibo da falha e, se o `Setup.exe` não abriu, religa o app instalado.
 * O recibo vem antes; erro ao religar vai para [onRelaunchFailure], sem sair daqui.
 */
internal fun handleUpdateScheduleFailure(
    version: String,
    reason: String,
    writeReceipt: (String, String) -> Unit,
    relaunch: () -> Unit,
    onRelaunchFailure: (Throwable) -> Unit
) {
    writeReceipt(version, reason)
    if (reason != SETUP_LAUNCH_REFUSED_REASON) return
    runCatching { relaunch() }.onFailure(onRelaunchFailure)
}
