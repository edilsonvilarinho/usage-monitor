package com.usagemonitor.presentation.ui

import com.usagemonitor.domain.entity.AppLanguage
import com.usagemonitor.domain.entity.TeamConnectionFailure

/** Nome da janela de presença. */
internal fun teamPresenceTitle(language: AppLanguage, isAdminOverview: Boolean = false): String {
    if (isAdminOverview) {
        return if (language == AppLanguage.PT) {
            "Conectados agora — todas as contas"
        } else {
            "Connected now — all accounts"
        }
    }
    return if (language == AppLanguage.PT) "Conectados agora" else "Connected now"
}

/**
 * Título da janela nomeando a conta.
 *
 * [isAdminOverview] vem de quem abriu a janela e não é inferido de
 * [accountLabel] em branco, pelo mesmo motivo de [teamUsageWindowTitle]: rótulo
 * vazio numa conta só cairia no ramo global.
 */
internal fun teamPresenceWindowTitle(
    language: AppLanguage,
    accountLabel: String?,
    isAdminOverview: Boolean = false
): String {
    val base = teamPresenceTitle(language, isAdminOverview)
    if (accountLabel.isNullOrBlank()) {
        return base
    }
    return "$base — $accountLabel"
}

/**
 * Rótulos da tela de presença.
 *
 * Reaproveita [CliSessionsLabels] e [TeamUsageLabels] onde o texto já existe —
 * máquina, status, pílula "ao vivo" e carimbo de última alteração são os mesmos
 * das outras telas, e traduzi-los de novo acabaria em textos divergentes.
 */
internal object TeamPresenceLabels {

    fun online(language: AppLanguage): String {
        return if (language == AppLanguage.PT) "Conectado" else "Connected"
    }

    fun offline(language: AppLanguage): String {
        return if (language == AppLanguage.PT) "Desconectado" else "Disconnected"
    }

    /** Legenda da coluna de identidade, na faixa de cabeçalho da lista. */
    fun columnMember(language: AppLanguage): String {
        return if (language == AppLanguage.PT) "Integrante" else "Member"
    }

    fun columnState(language: AppLanguage): String {
        return if (language == AppLanguage.PT) "Estado" else "State"
    }

    /**
     * O terceiro estado da coluna Estado.
     *
     * Era a legenda de uma coluna própria — "Trabalhando agora" — que carregava a
     * contagem de sessões e o carimbo do último turno. As duas viraram colunas, e
     * a palavra virou o valor que o estado assume quando há turno nos últimos
     * cinco minutos.
     */
    fun workingNow(language: AppLanguage): String {
        return if (language == AppLanguage.PT) "Trabalhando agora" else "Working now"
    }

    fun columnActiveSessions(language: AppLanguage): String {
        return if (language == AppLanguage.PT) "Sessões ativas" else "Active sessions"
    }

    fun columnLastSeen(language: AppLanguage): String {
        return if (language == AppLanguage.PT) "Último sinal" else "Last signal"
    }

    fun columnLastTurn(language: AppLanguage): String {
        return if (language == AppLanguage.PT) "Último turno" else "Last turn"
    }

    /** Agentes com turno nos últimos cinco minutos, somados por integrante. */
    fun activeAgents(count: Int, language: AppLanguage): String {
        return if (count == 1) {
            localized(language, "1 agente ativo (5 min)", "1 active agent (5 min)")
        } else {
            localized(language, "$count agentes ativos (5 min)", "$count active agents (5 min)")
        }
    }

    /** Célula sem carimbo: a máquina nunca reportou nada. */
    fun neverSeen(language: AppLanguage): String = "—"

    fun onlyOnline(language: AppLanguage): String {
        return if (language == AppLanguage.PT) "Somente conectados" else "Connected only"
    }

    fun filterPlaceholder(language: AppLanguage): String {
        return if (language == AppLanguage.PT) "Filtrar integrante" else "Filter member"
    }

    /** Nenhuma linha sobreviveu ao texto digitado, e o time não está vazio. */
    fun emptyQuery(query: String, language: AppLanguage): String {
        return if (language == AppLanguage.PT) {
            "Ninguém com \"$query\" no apelido ou na máquina."
        } else {
            "Nobody matching \"$query\" in alias or machine."
        }
    }

    fun thisMachine(language: AppLanguage): String {
        return if (language == AppLanguage.PT) "esta máquina" else "this machine"
    }

    fun lastSignal(instantLabel: String?, language: AppLanguage): String {
        if (instantLabel == null) {
            return neverReported(language)
        }
        return if (language == AppLanguage.PT) {
            "último sinal $instantLabel"
        } else {
            "last signal $instantLabel"
        }
    }

    fun lastTurn(instantLabel: String?, language: AppLanguage): String {
        if (instantLabel == null) {
            return if (language == AppLanguage.PT) "sem turno recente" else "no recent turn"
        }
        return if (language == AppLanguage.PT) {
            "último turno $instantLabel"
        } else {
            "last turn $instantLabel"
        }
    }

    fun neverReported(language: AppLanguage): String {
        return if (language == AppLanguage.PT) "nunca reportou" else "never reported"
    }

    /** Resumo do cabeçalho: quantos trabalham, quantos estão conectados, quantos há. */
    fun workingSummary(count: Int, language: AppLanguage): String {
        return if (language == AppLanguage.PT) {
            if (count == 1) "1 trabalhando" else "$count trabalhando"
        } else {
            if (count == 1) "1 working" else "$count working"
        }
    }

    fun onlineSummary(count: Int, language: AppLanguage): String {
        return if (language == AppLanguage.PT) {
            if (count == 1) "1 conectado" else "$count conectados"
        } else {
            if (count == 1) "1 connected" else "$count connected"
        }
    }

    fun knownSummary(count: Int, language: AppLanguage): String {
        return if (language == AppLanguage.PT) {
            if (count == 1) "1 conhecido" else "$count conhecidos"
        } else {
            if (count == 1) "1 known" else "$count known"
        }
    }

    /** Quantos da conta estão conectados, para a faixa da visão global. */
    fun groupSummary(online: Int, total: Int, language: AppLanguage): String {
        return if (language == AppLanguage.PT) {
            "$online de $total conectados"
        } else {
            "$online of $total connected"
        }
    }

    /**
     * Os dois agregados da conta numa frase só, para a faixa da visão global.
     *
     * Juntos e não em células separadas porque a faixa reserva as mesmas colunas
     * da linha, e nenhuma delas tem por valor "1 trabalhando": um número cru sob
     * a legenda "Último turno" diria uma coisa e valeria outra. A frase se
     * descreve e por isso pode atravessar as três colunas que a conta não tem.
     */
    fun accountBandSummary(
        online: Int,
        total: Int,
        working: Int,
        language: AppLanguage
    ): String {
        return "${groupSummary(online, total, language)} · ${workingSummary(working, language)}"
    }

    fun empty(language: AppLanguage): String {
        return if (language == AppLanguage.PT) {
            "Ninguém apareceu ainda. Cada máquina reporta ao abrir o app."
        } else {
            "Nobody has shown up yet. Each machine reports when the app opens."
        }
    }

    fun emptyFiltered(language: AppLanguage): String {
        return if (language == AppLanguage.PT) {
            "Ninguém conectado agora. Desligue o filtro para ver o time inteiro."
        } else {
            "Nobody connected right now. Turn off the filter to see the whole team."
        }
    }

    fun error(message: String, language: AppLanguage): String {
        return if (language == AppLanguage.PT) {
            "Não foi possível ler a presença do time: $message"
        } else {
            "Could not read team presence: $message"
        }
    }

    fun deleteAccount(language: AppLanguage): String {
        return if (language == AppLanguage.PT) "Apagar conta do servidor" else "Delete account data"
    }

    fun deleteAccountTitle(language: AppLanguage): String {
        return if (language == AppLanguage.PT) "Apagar a conta inteira?" else "Delete whole account?"
    }

    /**
     * Texto da confirmação, com o custo real e com a única trava que existe.
     *
     * Apagar não impede a conta de voltar: envio e presença reivindicam sozinhos,
     * então uma máquina que ainda participe dela a recria na batida seguinte.
     * Omitir isso faria o administrador achar que a limpeza falhou.
     */
    fun deleteAccountWarning(
        accountKey: String,
        memberCount: Int,
        language: AppLanguage
    ): String {
        return if (language == AppLanguage.PT) {
            "A conta $accountKey, os $memberCount integrante(s) dela e todo o consumo já " +
                "enviado serão apagados do servidor. Isto não tem volta. Se alguma máquina " +
                "ainda participar dessa conta, ela reaparece no próximo sinal — desmarque a " +
                "conta lá, ou reduza o limite de contas da chave."
        } else {
            "Account $accountKey, its $memberCount member(s) and all usage already reported " +
                "will be deleted from the server. This cannot be undone. If any machine still " +
                "reports for this account it will come back on the next signal — unselect the " +
                "account there, or lower the key's account limit."
        }
    }

    fun confirmAccountDeletion(language: AppLanguage): String {
        return if (language == AppLanguage.PT) "Apagar" else "Delete"
    }

    /** A própria conta não pode ser apagada: esta máquina a recriaria. */
    fun cannotDeleteOwnAccount(language: AppLanguage): String {
        return if (language == AppLanguage.PT) {
            "esta máquina participa desta conta"
        } else {
            "this machine reports for this account"
        }
    }

    /** Ação só existe na visão global: a credencial é o token admin (#494). */
    fun actionError(message: String, language: AppLanguage, failure: TeamConnectionFailure? = null): String {
        val reason = if (failure == null) {
            message
        } else {
            TeamConnectionLabels.headline(failure, TeamCredentialKind.ADMIN_TOKEN, language)
        }
        return localized(language, "Não foi possível concluir a remoção: $reason", "Could not complete the removal: $reason")
    }

    /**
     * Aviso de relógios divergentes.
     *
     * A tela avisa em vez de mostrar um número errado com cara de certo: o
     * carimbo de presença vem do relógio do servidor, e sem NTP nos dois lados a
     * coluna de estado deixa de significar o que promete.
     */
    fun clockSkewNotice(minutes: Long, language: AppLanguage): String {
        return if (language == AppLanguage.PT) {
            "Os relógios desta máquina e do servidor divergem em cerca de " +
                "$minutes min. A coluna Estado pode estar errada."
        } else {
            "This machine's clock and the server's differ by about " +
                "$minutes min. The State column may be wrong."
        }
    }
}
