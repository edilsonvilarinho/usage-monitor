package com.usagemonitor.presentation.ui

/**
 * O que a HUD faz enquanto uma janela ocupa a tela inteira.
 *
 * `KEEP` é o padrão e nunca lê o estado da tela. Um valor gravado desconhecido também lê `KEEP`.
 */
enum class HudFullScreenMode { KEEP, RETRACT, HIDE }
