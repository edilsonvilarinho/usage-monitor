; Unicode: o instalador le e regrava o PATH do usuario, que o registro guarda em
; UTF-16. No modo ANSI o ReadRegStr converte para a pagina de codigo do sistema, e
; uma entrada com caractere fora dela voltaria com `?` (ou trocada por "best-fit")
; e seria regravada assim. Este script e o license.txt sao ASCII, entao nada
; existente muda de codificacao.
Unicode true

!include "MUI2.nsh"
!include "LogicLib.nsh"
!include "FileFunc.nsh"

SetCompressor zlib

; -----------------------------------------------
; Semantica do NSIS medida nesta base (atividade A02 do plano de auto-update,
; docs/planos/atualizacao-automatica-windows-execucao.md). Medido com o makensis
; 3.x desta maquina, instalador compilado e executado de verdade -- nao e
; documentacao lembrada. Refazer as medidas antes de contrariar qualquer item.
;
; 1. MessageBox sem /SD EXIBE E BLOQUEIA mesmo com /S. O probe rodou 12s e foi
;    morto por timeout com o log parado antes do desvio. Todo MessageBox deste
;    arquivo precisa, portanto, de /SD -- sem ele qualquer execucao silenciosa
;    fica pendurada num dialogo que ninguem ve. Hoje resta um so, no caminho de
;    falha de RemoveForeignInstall, com /SD IDOK. O MessageBox que perguntava
;    sobre a instalacao anterior saiu: ver o comentario no .onInit.
;
; 2. Flag de erro:
;    - comando bem-sucedido NAO limpa a flag; ela e sticky ate ClearErrors ou
;      IfErrors (CreateDirectory e Rename com sucesso deixaram SET um SetErrors
;      anterior);
;    - IfErrors LIMPA a flag ao ler: duas leituras seguidas de um SetErrors dao
;      SET e depois clean;
;    - RMDir /r sobre diretorio inexistente NAO seta a flag;
;    - ${GetOptions} com a opcao ausente SETA a flag;
;    - ${GetOptions} "/UPDATE" CASA com "/UPDATEPID=123" e devolve "PID=123":
;      prefixo e ambiguo, opcoes precisam de nomes que nao sejam prefixo um do
;      outro (/UPDATE e /PID= servem, /UPDATE e /UPDATEPID= nao).
;    Consequencia: ClearErrors imediatamente antes da operacao cuja falha
;    importa, e IfErrors imediatamente depois -- que ja consome a flag.
;
; 3. Abort dentro de Section sob /S: exit code 2, .onInstFailed RODA,
;    .onInstSuccess nao roda, e as Sections seguintes nao rodam. Nao trava.
;    SetErrorLevel n + Quit sai com exit n e nao roda nenhuma das duas.
;
; 4. SectionSetFlags exige que a Function que a chama esteja declarada DEPOIS
;    das Sections -- indice de secao e resolvido em tempo de compilacao, e a
;    referencia adiantada nao compila. Guardar o corpo da Section por variavel
;    tem o mesmo efeito e nao exige reordenar o arquivo.
; -----------------------------------------------

; -----------------------------------------------
; General
; -----------------------------------------------
; A versao real vem da tag (#344): `buildNsisInstaller` passa /DPRODUCT_VERSION.
; Este default so vale para `makensis` direto e nao e mais atualizado por release.
!ifndef PRODUCT_VERSION
!define PRODUCT_VERSION "1.0.0"
!endif

; Payload e destino parametrizaveis. Os defaults sao exatamente os caminhos que o
; buildNsisInstaller do Gradle usa hoje, entao o build de release nao muda: quem
; passa /D e o roteiro de cenarios (src/installer/test/Invoke-UpdateScenarios.ps1),
; que precisa compilar ESTE arquivo -- e nao uma copia dele -- contra um payload
; minusculo. Cenario que testa um .nsi paralelo nao testa o instalador que sai no
; release.
!ifndef APP_FILES_DIR
!define APP_FILES_DIR "..\..\build\installer\files"
!endif

!ifndef OUTPUT_FILE
!define OUTPUT_FILE "..\..\build\installer\UsageMonitor-Setup-${PRODUCT_VERSION}.exe"
!endif

; Estado do modo /UPDATE.
Var UpdateMode        ; 1 quando o instalador foi chamado com /UPDATE
Var UpdatePid         ; pid do processo que esta saindo; so vai para o recibo
Var UpdateStaging     ; $INSTDIR.new -- arvore nova antes da troca
Var UpdateBackup      ; $INSTDIR.old -- instalacao anterior durante a troca
Var PreviousVersion   ; DisplayVersion lido antes de o registro ser sobrescrito
; Desfecho do PATH do usuario para o install.log (#464): o DetailPrint nao fica
; em lugar nenhum, e o relato chegou com um log que nao dizia por que faltou a entrada.
Var UserPathOutcome

; Parametrizavel pela mesma razao de APP_FILES_DIR, e com um motivo mais forte: a
; chave HKCU de desinstalacao, o atalho do Menu Iniciar e o do desktop derivam
; deste nome. Um cenario de teste rodando com o nome de producao APAGARIA o atalho
; e sobrescreveria o registro da instalacao real de quem roda a suite.
!ifndef PRODUCT_NAME
!define PRODUCT_NAME "Usage Monitor"
!endif

; O nome do valor na chave Run NAO deriva de PRODUCT_NAME -- ele e literal e o
; AutoStartManager do app le exatamente esta string. Por isso precisa de um
; !ifndef proprio: sem ele, um cenario de teste rodando com outro PRODUCT_NAME
; ainda assim sobrescreve a entrada de inicializacao REAL de quem roda a suite,
; apontando-a para o diretorio descartavel do teste. Aconteceu ao validar a
; atividade A16, e o valor teve de ser restaurado a mao.
!ifndef AUTO_START_VALUE_NAME
!define AUTO_START_VALUE_NAME "UsageMonitor"
!endif

; UpgradeCode das instalacoes MSI que este instalador remove por baixo. E o mesmo
; valor de `upgradeUuid` no build.gradle.kts -- ate a v37 o release publicava
; tambem um .msi, e os dois gravavam nesta mesma pasta.
;
; !ifndef pelo mesmo motivo de AUTO_START_VALUE_NAME, e com um motivo mais forte:
; um cenario de teste rodando com o UpgradeCode de producao DESINSTALARIA o MSI
; real da maquina de quem roda a suite. E literalmente o acidente ja ocorrido
; duas vezes na A16 -- com a chave Run e com o atalho do Menu Iniciar.
!ifndef MSI_UPGRADE_CODE
!define MSI_UPGRADE_CODE "{D26C4B79-9F2B-4CE5-B94E-E2E6A2A9E4A4}"
!endif
!define PRODUCT_PUBLISHER "Usage Monitor"
!define PRODUCT_UNINST_KEY "Software\Microsoft\Windows\CurrentVersion\Uninstall\${PRODUCT_NAME}"
!define LOG_FILE "$INSTDIR\install.log"
!define APP_ICON "..\desktopMain\resources\icons\app_icon.ico"
; -----------------------------------------------
; Installer attributes
; -----------------------------------------------
Name "${PRODUCT_NAME} ${PRODUCT_VERSION}"
OutFile "${OUTPUT_FILE}"
InstallDir "$LOCALAPPDATA\${PRODUCT_NAME}"
InstallDirRegKey HKCU "${PRODUCT_UNINST_KEY}" "InstallLocation"
RequestExecutionLevel user
Icon "${APP_ICON}"
UninstallIcon "${APP_ICON}"
!define MUI_ICON "${APP_ICON}"
!define MUI_UNICON "${APP_ICON}"

; -----------------------------------------------
; Pages
; -----------------------------------------------
!insertmacro MUI_PAGE_WELCOME
!insertmacro MUI_PAGE_LICENSE "license.txt"
!insertmacro MUI_PAGE_DIRECTORY
!insertmacro MUI_PAGE_COMPONENTS
!insertmacro MUI_PAGE_INSTFILES
!define MUI_FINISHPAGE_RUN "$INSTDIR\Usage Monitor.exe"
!insertmacro MUI_PAGE_FINISH
!insertmacro MUI_UNPAGE_CONFIRM
!insertmacro MUI_UNPAGE_INSTFILES

; -----------------------------------------------
; Languages
; -----------------------------------------------
!insertmacro MUI_LANGUAGE "PortugueseBR"
!insertmacro MUI_LANGUAGE "English"

; Evitar MUI_FINISHPAGE_RUN_TEXT com LangString aqui: esse caminho e o suspeito
; de esconder o checkbox no finish page em algumas builds.
LangString MUI_TEXT_FINISH_RUN ${LANG_PORTUGUESEBR} "&Iniciar o Usage Monitor agora"
LangString MUI_TEXT_FINISH_RUN ${LANG_ENGLISH} "&Launch Usage Monitor now"

; -----------------------------------------------
; Installer Functions
; -----------------------------------------------

; Remove por baixo o que nao foi escrito por este instalador, sem perguntar nada.
;
; Motivo: ate a v37 o release publicava tambem um .msi, e os dois instaladores
; gravavam no MESMO %LOCALAPPDATA%\Usage Monitor. Sem este tratamento, quem esta
; no MSI e roda o Setup.exe nao ve aviso nenhum -- sem a chave HKCU do NSIS o
; .onInit pula direto para `done` -- e o `File /r` grava por cima, deixando duas
; entradas em "Aplicativos e recursos", os jars da versao antiga na pasta (o
; jpackage nomeia com versao + hash, entao o arquivo novo nao substitui o velho)
; e um registro do Windows Installer capaz de remover arquivos da versao nova.
;
; Semantica medida em 2026-08-24 sobre o MSI real do v37.0.0 (A02 do plano em
; docs/planos/instalador-unico-windows-execucao.md). Refazer as medidas antes de
; contrariar qualquer item:
;
; 1. O Restart Manager NAO fecha o app sob `msiexec /x /qn`. Com o app rodando:
;    exit 3010, os dois processos vivos e 69 arquivos na pasta. Com o app
;    fechado, duas passadas: exit 0 e pasta removida por completo. Por isso o
;    taskkill vem antes, e por isso 3010 NAO e sucesso aqui.
; 2. `taskkill` sem /F nao fecha: 1 dos 2 processos sobreviveu a 20 s. Com /F
;    encerra em 0,1 s. O nome da imagem sai sempre de PRODUCT_NAME: comando com
;    alcance fora do $INSTDIR nao pode agir fora do produto (#78). Nunca filtrar
;    por `java.exe` -- e o que a Section "Uninstall" fazia ate a #88, e aquilo
;    matava toda JVM da maquina sem tocar em processo nenhum do app.
; 3. Depois de um 3010 a entrada de ARP some e o vinculo de UpgradeCode e
;    apagado, com os arquivos ainda no disco: MsiEnumRelatedProducts devolve 259
;    e nao ve o residuo. Por isso a deteccao por UpgradeCode nao basta e existe a
;    segunda guarda, por ausencia do Uninstall.exe -- o mesmo sinal que o
;    WindowsInstallOriginResolver usa, e que cobre tambem a copia manual de pasta.
; 4. `ExecWait` nao pendura com o mutex _MSIExecute tomado: a segunda operacao
;    esperou 1,98 s e completou.
Function RemoveForeignInstall
    ; $2 = precisa agir  $3 = ProductCode  $4 = retorno do msi.dll
    ; $5 = remocoes feitas  $7 = exit code do processo
    StrCpy $2 0

    System::Call 'msi::MsiEnumRelatedProductsW(w "${MSI_UPGRADE_CODE}", i 0, i 0, w .r3) i .r4'
    ${If} $4 == 0
        StrCpy $2 1
    ${EndIf}

    ; Arvore que existe e nao tem o desinstalador do NSIS nao foi escrita por
    ; este instalador. Cobre o residuo de um 3010 anterior, em que ja nao ha
    ; produto MSI registrado para encontrar.
    ${If} ${FileExists} "$INSTDIR\*.*"
    ${AndIfNot} ${FileExists} "$INSTDIR\Uninstall.exe"
        StrCpy $2 1
    ${EndIf}

    ${If} $2 == 0
        Return
    ${EndIf}

    DetailPrint "Removing a previous installation that was not created by this installer..."

    ; O msiexec /qn nao consegue fechar o app sozinho, e o `File /r` adiante nao
    ; sobrescreve executavel em uso. Retorno 128 significa apenas que nao havia
    ; processo, e nao e falha.
    ;
    ; O nome da imagem deriva de PRODUCT_NAME em vez de ser literal, e nao e
    ; detalhe: este e o unico comando desta funcao com alcance fora do diretorio
    ; de instalacao. Com o nome fixo, uma rodada do roteiro de cenarios mataria o
    ; Usage Monitor REAL de quem executa a suite -- a mesma familia de acidente
    ; que ja custou a chave Run e o atalho do Menu Iniciar na A16. Em producao o
    ; valor e identico, porque o executavel se chama "Usage Monitor.exe".
    ExecWait '"$SYSDIR\taskkill.exe" /F /IM "${PRODUCT_NAME}.exe"' $7

    StrCpy $5 0

msiRemoveLoop:
    ; Sempre o indice 0: cada remocao bem-sucedida encolhe a enumeracao, e
    ; incrementar o indice pularia o produto seguinte. O teto de 8 existe para
    ; que um produto que se recusa a sair nao vire laco infinito.
    ${If} $5 >= 8
        StrCpy $R6 "msi-removal-loop"
        Goto msiRemoveFailed
    ${EndIf}

    System::Call 'msi::MsiEnumRelatedProductsW(w "${MSI_UPGRADE_CODE}", i 0, i 0, w .r3) i .r4'
    ${If} $4 != 0
        ; 259 = ERROR_NO_MORE_ITEMS. Qualquer outro retorno tambem encerra o
        ; laco: nao ha produto que se possa nomear para remover.
        Goto msiRemoveDone
    ${EndIf}

    DetailPrint "Removing MSI product $3..."
    ExecWait '"$SYSDIR\msiexec.exe" /x $3 /qn REBOOT=ReallySuppress' $7

    ; 0 = removido. 1605 = produto ausente, ou seja, ja nao esta la.
    ; 3010 NAO entra: medido, ele significa "registro removido, arquivos
    ; mantidos", que e exatamente o estado que o `File /r` nao pode encontrar.
    ${If} $7 != 0
    ${AndIf} $7 != 1605
        StrCpy $R6 "msi-removal-failed-$7"
        Goto msiRemoveFailed
    ${EndIf}

    IntOp $5 $5 + 1
    Goto msiRemoveLoop

msiRemoveDone:
    ; Segunda guarda, e a razao dela esta no item 3 do bloco acima.
    ${If} ${FileExists} "$INSTDIR\*.*"
    ${AndIfNot} ${FileExists} "$INSTDIR\Uninstall.exe"
        DetailPrint "Clearing files left behind by the previous installation..."
        RMDir /r "$INSTDIR"
        ${If} ${FileExists} "$INSTDIR\*.*"
            StrCpy $R6 "foreign-tree-not-removed"
            Goto msiRemoveFailed
        ${EndIf}
    ${EndIf}
    Return

msiRemoveFailed:
    ; Continuar produziria justamente a instalacao dupla que esta funcao existe
    ; para evitar, entao a instalacao para. O usuario nao escolhe nada aqui, so
    ; fica sabendo que nao deu -- falhar visivel e melhor que corromper invisivel.
    ;
    ; /SD IDOK porque MessageBox sem /SD EXIBE E BLOQUEIA mesmo sob /S (item 1 do
    ; cabecalho deste arquivo). SetErrorLevel + Quit e nao Abort: Abort aqui e no
    ; .onInit, fora de Section, e o par medido na A02 e este.
    MessageBox MB_OK|MB_ICONSTOP "Nao foi possivel remover a instalacao anterior do ${PRODUCT_NAME} ($R6). A instalacao foi cancelada para nao deixar duas instalacoes na mesma pasta." /SD IDOK
    StrCpy $R5 "failed"
    Call WriteUpdateReceipt
    SetErrorLevel 4
    Quit
FunctionEnd

Function .onInit
    SetShellVarContext current

    StrCpy $UpdateMode 0
    StrCpy $UpdatePid ""
    StrCpy $UpdateStaging "$INSTDIR.new"
    StrCpy $UpdateBackup "$INSTDIR.old"

    ${GetParameters} $R0
    ClearErrors
    ${GetOptions} $R0 "/UPDATE" $R1
    ${IfNot} ${Errors}
        StrCpy $UpdateMode 1
    ${EndIf}
    ; /PID= e nao /UPDATEPID=: medido na A02 que ${GetOptions} "/UPDATE" casa com
    ; "/UPDATEPID=123" e devolve "PID=123". Opcoes que sao prefixo uma da outra
    ; nao dao para distinguir.
    ClearErrors
    ${GetOptions} $R0 "/PID=" $UpdatePid

    ; Versao que esta instalada, lida ANTES de o registro ser sobrescrito: e ela
    ; que o recibo chama de previousVersion.
    ClearErrors
    ReadRegStr $PreviousVersion HKCU "${PRODUCT_UNINST_KEY}" "DisplayVersion"

    ${If} $UpdateMode == 1
        ; O caminho de update nao pergunta nada e nao desinstala nada. O
        ; MessageBox abaixo EXIBE E BLOQUEIA mesmo sob /S (medido na A02): passar
        ; por ele numa execucao silenciosa deixaria o processo pendurado num
        ; dialogo que ninguem ve, para sempre.
        Return
    ${EndIf}

    ; Antes de qualquer escrita: os dois instaladores usam a mesma pasta, e
    ; instalar primeiro para desinstalar depois faria o msiexec apagar o que este
    ; instalador acabou de gravar. Fora do caminho /UPDATE de proposito -- la o
    ; portao de origem ja garante que nao ha MSI, e um ExecWait a mais no fluxo
    ; silencioso seria risco sem contrapartida.
    Call RemoveForeignInstall

    ; Instalacao anterior deste instalador. NAO ha pergunta aqui, e a remocao do
    ; MessageBox que existia e o ponto da mudanca: ele nunca ofereceu escolha
    ; real. "Nao" produzia instalacao dupla, e "Sim" so era seguro quando o
    ; desinstalador existia de fato -- coisa que o instalador sabe checar melhor
    ; que o usuario. Alem disso, qualquer pergunta aqui contraria o requisito de
    ; a migracao acontecer por baixo, sem acao de quem instala.
    ReadRegStr $0 HKCU "${PRODUCT_UNINST_KEY}" "UninstallString"
    StrCmp $0 "" done

    ; Onde a chave diz que a instalacao esta. Julgar pelo conteudo de $INSTDIR
    ; daria a resposta errada para uma chave que aponta para outra pasta.
    ReadRegStr $6 HKCU "${PRODUCT_UNINST_KEY}" "InstallLocation"
    ${If} $6 == ""
        StrCpy $6 "$INSTDIR"
    ${EndIf}

    ${If} ${FileExists} "$6\Uninstall.exe"
        ; Desinstalador presente: a chave descreve uma instalacao deste
        ; instalador, e ele fecha o app por conta propria antes de apagar.
        ;
        ; `_?=` nao e opcional. Sem ele o desinstalador do NSIS se COPIA para
        ; %TEMP% e o processo original retorna imediatamente: o ExecWait termina
        ; na hora, a instalacao grava os arquivos novos e a copia em %TEMP%
        ; apaga tudo logo depois. Com `_?=` ele roda no lugar e o ExecWait espera
        ; de verdade -- em troca, o desinstalador nao se remove, e por isso o
        ; RMDir abaixo continua sendo necessario.
        ;
        ; Medido: o cenario S6 reprovou com 'v1' esperado e '<ausente>' obtido, e
        ; com atalho e chave Run tambem apagados por baixo da instalacao nova.
        ExecWait '$0 _?=$6'
        DeleteRegKey HKCU "${PRODUCT_UNINST_KEY}"
        DeleteRegValue HKCU "Software\Microsoft\Windows\CurrentVersion\Run" "${PRODUCT_NAME}"
        DeleteRegValue HKCU "Software\Microsoft\Windows\CurrentVersion\Run" "${AUTO_START_VALUE_NAME}"
        RMDir /r "$INSTDIR"
    ${Else}
        ; Chave orfa: aponta para um Uninstall.exe que nao existe. Foi o estado
        ; medido nesta maquina em 2026-08-24 -- chave do NSIS em 23.0.0 sobrevivendo
        ; a uma migracao para o MSI, com o desinstalador ja apagado. Aqui o codigo
        ; antigo perguntava, e o "Sim" rodava ExecWait num arquivo ausente, que
        ; falha em silencio, e em seguida apagava recursivamente a arvore que o
        ; Windows Installer registra.
        ;
        ; So a chave sai. Os arquivos, se havia, ja foram tratados por
        ; RemoveForeignInstall, que roda antes justamente por isto.
        DetailPrint "Clearing a stale uninstall entry from a previous version..."
        DeleteRegKey HKCU "${PRODUCT_UNINST_KEY}"
    ${EndIf}

done:
    ${IfNot} ${Silent}
        !insertmacro MUI_LANGDLL_DISPLAY
    ${EndIf}
FunctionEnd

Function .onInstSuccess
    ${If} $UpdateMode != 1
        Return
    ${EndIf}
    ; Exec e nao ExecWait: bloquear o fluxo de sucesso e o congelamento na
    ; tela final que a skill do instalador documenta. O recibo ja foi escrito
    ; na secao, antes daqui.
    ClearErrors
    Exec '"$INSTDIR\Usage Monitor.exe"'
    IfErrors relaunchRefused
    ; O app novo subiu: so agora o backup da versao anterior pode sair.
    RMDir /r "$UpdateBackup"
    Return

relaunchRefused:
    ; Exec nao criou o processo (#756): sem app rodando, a atualizacao nao termina
    ; aqui. A versao anterior volta do backup, que ainda existe.
    SetOutPath "$TEMP"
    ; SetOutPath "$TEMP" so solta o diretorio para o Rename; o app restaurado
    ; precisa de $INSTDIR como diretorio de trabalho, nunca o %TEMP%.
    ClearErrors
    Rename "$INSTDIR" "$UpdateStaging"
    IfErrors relaunchKeepNew
    ClearErrors
    Rename "$UpdateBackup" "$INSTDIR"
    IfErrors relaunchUndoAside
    RMDir /r "$UpdateStaging"
    ${If} $PreviousVersion != ""
        WriteRegStr HKCU "${PRODUCT_UNINST_KEY}" "DisplayVersion" "$PreviousVersion"
    ${EndIf}
    StrCpy $R5 "failed"
    StrCpy $R6 "new-version-launch-refused"
    Call WriteUpdateReceipt
    DetailPrint "New version did not start; previous version restored."
    SetOutPath "$INSTDIR"
    Exec '"$INSTDIR\Usage Monitor.exe"'
    SetErrorLevel 3
    Quit

relaunchUndoAside:
    ; O backup nao voltou: devolve a versao nova ao $INSTDIR para nao deixar a
    ; instalacao sem arquivos.
    Rename "$UpdateStaging" "$INSTDIR"

relaunchKeepNew:
    StrCpy $R5 "failed"
    StrCpy $R6 "restore-failed"
    Call WriteUpdateReceipt
    DetailPrint "New version did not start and the previous version could not be restored."
    SetErrorLevel 3
    Quit
FunctionEnd

; Segunda linha de defesa. O desenho da secao ja deixa o $INSTDIR intacto em todo
; caminho de erro que ele controla, mas `File /r` sem /nonfatal ABORTA a
; instalacao por conta propria, sem passar por rotulo nenhum. Medido na A02:
; Abort dentro de Section sob /S roda este callback.
Function .onInstFailed
    ${If} $UpdateMode == 1
    ${AndIf} ${FileExists} "$UpdateBackup\*.*"
    ${AndIfNot} ${FileExists} "$INSTDIR\*.*"
        Rename "$UpdateBackup" "$INSTDIR"
        DetailPrint "Update failed; previous installation restored."
    ${EndIf}
FunctionEnd

; Recibo da tentativa, em $R5 (status) e $R6 (motivo). Escrito antes do
; relancamento e tambem nos caminhos de falha: atualizacao silenciosa que falha e
; invisivel por natureza, e sem isto nada no disco registra que houve tentativa.
Function WriteUpdateReceipt
    CreateDirectory "$PROFILE\.usage-monitor"
    ClearErrors
    FileOpen $R4 "$PROFILE\.usage-monitor\update-receipt.properties" w
    IfErrors receiptDone
    FileWrite $R4 "version=${PRODUCT_VERSION}$\r$\n"
    FileWrite $R4 "previousVersion=$PreviousVersion$\r$\n"
    FileWrite $R4 "status=$R5$\r$\n"
    FileWrite $R4 "reason=$R6$\r$\n"
    FileWrite $R4 "pid=$UpdatePid$\r$\n"
    FileClose $R4
receiptDone:
FunctionEnd

; PATH do usuario para o comando de linha (#418, #464): sem a pasta no PATH, o
; `usage-monitor` so roda pelo caminho completo do exe. A instalacao acrescenta a
; pasta ao fim de HKCU\Environment\Path quando ela nao esta em nenhuma posicao; a
; desinstalacao tira toda entrada igual a ela. So o valor do usuario e tocado -- o
; do sistema exige administrador, e este instalador roda como usuario.
;
; Regra de seguranca: o valor NUNCA passa por uma string do NSIS. O build oficial
; (o que o CI e a release instalam) guarda ate NSIS_MAX_STRLEN = 1024 caracteres;
; valor maior volta vazio ou cortado, e regrava-lo apagaria o PATH do usuario (D1
; da revisao do PR #456). Ate a #464 a saida era recusar o valor acima disso, e um
; PATH comum de 1051 caracteres ficava sem a entrada. Agora o valor e lido para um
; buffer do plugin System, varrido e recomposto ali, e gravado por RegSetKeyValueW.
; Plano em docs/planos/path-usuario-longo-464-execucao.md.
;
; Registradores: as funcoes abaixo usam $R0-$R9 livremente. Quem chama nao guarda
; nada neles (a Section so le $R5/$R6 depois de grava-los).

!define HKCU_ROOT 0x80000001
; RRF_RT_REG_SZ | RRF_RT_REG_EXPAND_SZ | RRF_NOEXPAND: valor bruto, %VAR% sem expandir.
!define RRF_RAW_STRING 0x10000006
!define REG_EXPAND_SZ 2
!define CSTR_EQUAL 2
; Teto do Windows para o valor de uma variavel de ambiente, sem o terminador.
!define USER_PATH_MAX_CHARS 32767

; WM_SETTINGCHANGE avisa as janelas abertas; um terminal ja aberto so ve a mudanca
; depois de reaberto. HWND_BROADCAST = 0xFFFF, WM_SETTINGCHANGE = 0x1A,
; SMTO_ABORTIFHUNG = 0x2.
!macro BROADCAST_ENVIRONMENT_CHANGE
    System::Call 'user32::SendMessageTimeout(p 0xFFFF, i 0x1A, p 0, t "Environment", i 0x2, i 5000, *p .R0)'
!macroend

!macro USER_PATH_FUNCTIONS UN
; Le o Path bruto para um buffer nativo: $R7 = endereco (0 sem buffer) e $R9 =
; capacidade em bytes, com folga para ";<pasta>;". $R6 = "ok", "missing" (valor
; ausente) ou "unsafe" (tipo inesperado, erro de leitura ou valor que cresceu
; entre as duas leituras). So com "ok" ha buffer, e quem chama o libera.
Function ${UN}ReadUserPath
    StrCpy $R7 0
    StrCpy $R9 0
    System::Call 'advapi32::RegGetValueW(p ${HKCU_ROOT}, w "Environment", w "Path", i ${RRF_RAW_STRING}, p 0, p 0, *i .R1) i .R0'
    ${If} $R0 = 2
        ; ERROR_FILE_NOT_FOUND
        StrCpy $R6 "missing"
        Return
    ${EndIf}
    ${If} $R0 <> 0
        StrCpy $R6 "unsafe"
        Return
    ${EndIf}
    ; $R1 = bytes em UTF-16 com o terminador. Folga: separador, pasta, `;` final e
    ; um terminador a mais.
    StrLen $R2 $INSTDIR
    IntOp $R2 $R2 + 3
    IntOp $R2 $R2 * 2
    IntOp $R9 $R1 + $R2
    System::Alloc $R9
    Pop $R7
    ${If} $R7 = 0
        StrCpy $R9 0
        StrCpy $R6 "unsafe"
        Return
    ${EndIf}
    ; Segunda leitura limitada ao tamanho medido: valor que cresceu entre as duas
    ; chamadas devolve ERROR_MORE_DATA, e nada e tocado. A folga fica livre para a
    ; composicao.
    System::Call 'advapi32::RegGetValueW(p ${HKCU_ROOT}, w "Environment", w "Path", i ${RRF_RAW_STRING}, p 0, p R7, *i R1) i .R0'
    ${If} $R0 <> 0
        System::Free $R7
        StrCpy $R7 0
        StrCpy $R9 0
        StrCpy $R6 "unsafe"
        Return
    ${EndIf}
    StrCpy $R6 "ok"
FunctionEnd

; Varre o buffer $R7 entrada a entrada (separador `;`) e conta em $R5 as entradas
; iguais a $INSTDIR (CompareStringOrdinal sem caixa, como o Windows compara
; caminhos). Com $R8 <> 0, copia para $R8 -- buffer de $R9 bytes -- as demais
; entradas, vazias inclusive, byte a byte e na mesma ordem.
Function ${UN}UserPathWithoutInstallDir
    StrCpy $R5 0
    ; $R6 = 1 depois da primeira entrada copiada; $R4 = inicio da entrada; $R0 =
    ; ponto de escrita em $R8.
    StrCpy $R6 0
    StrCpy $R4 $R7
    StrCpy $R0 $R8
nextEntry:
    ; 59 = `;`. $R1 = separador da entrada, ou 0 na ultima; $R2 = caracteres dela.
    System::Call 'shlwapi::StrChrW(p R4, i 59) p .R1'
    ${If} $R1 = 0
        System::Call 'kernel32::lstrlenW(p R4) i .R2'
    ${Else}
        IntPtrOp $R2 $R1 - $R4
        IntOp $R2 $R2 / 2
    ${EndIf}
    System::Call 'kernel32::CompareStringOrdinal(p R4, i R2, w "$INSTDIR", i -1, i 1) i .R3'
    ${If} $R3 = ${CSTR_EQUAL}
        IntOp $R5 $R5 + 1
    ${ElseIf} $R8 <> 0
        ${If} $R6 = 1
            System::Call '*$R0(&i2 59)'
            IntPtrOp $R0 $R0 + 2
        ${EndIf}
        IntOp $R3 $R2 * 2
        System::Call 'kernel32::RtlMoveMemory(p R0, p R4, i R3)'
        IntPtrOp $R0 $R0 + $R3
        StrCpy $R6 1
    ${EndIf}
    ${If} $R1 <> 0
        IntPtrOp $R4 $R1 + 2
        Goto nextEntry
    ${EndIf}
    ${If} $R8 <> 0
        System::Call '*$R0(&i2 0)'
    ${EndIf}
FunctionEnd

; Grava o buffer $R7 como o Path do usuario, REG_EXPAND_SZ como o Windows o cria.
; $R0 = codigo do RegSetKeyValueW (0 = gravado).
Function ${UN}WriteUserPath
    System::Call 'kernel32::lstrlenW(p R7) i .R1'
    IntOp $R1 $R1 + 1
    IntOp $R1 $R1 * 2
    System::Call 'advapi32::RegSetKeyValueW(p ${HKCU_ROOT}, w "Environment", w "Path", i ${REG_EXPAND_SZ}, p R7, i R1) i .R0'
FunctionEnd
!macroend

!insertmacro USER_PATH_FUNCTIONS ""
!insertmacro USER_PATH_FUNCTIONS "un."

Function AddInstallDirToUserPath
    Call ReadUserPath
    ${If} $R6 == "unsafe"
        StrCpy $UserPathOutcome "unchanged (unreadable)"
        DetailPrint "PATH do usuario ilegivel: nao alterado."
        Return
    ${EndIf}
    ${If} $R6 == "missing"
        WriteRegExpandStr HKCU "Environment" "Path" $INSTDIR
        !insertmacro BROADCAST_ENVIRONMENT_CHANGE
        StrCpy $UserPathOutcome "added"
        DetailPrint "Pasta de instalacao adicionada ao PATH do usuario."
        Return
    ${EndIf}
    StrCpy $R8 0
    Call UserPathWithoutInstallDir
    ${If} $R5 > 0
        System::Free $R7
        StrCpy $UserPathOutcome "already present"
        DetailPrint "PATH do usuario ja contem a pasta de instalacao."
        Return
    ${EndIf}
    ; Tamanho final contado antes de compor: valor, pasta e um separador.
    System::Call 'kernel32::lstrlenW(p R7) i .R1'
    StrLen $R2 $INSTDIR
    IntOp $R3 $R1 + $R2
    IntOp $R3 $R3 + 1
    ${If} $R3 > ${USER_PATH_MAX_CHARS}
        System::Free $R7
        StrCpy $UserPathOutcome "unchanged (over 32767 characters)"
        DetailPrint "PATH do usuario cheio: a pasta de instalacao nao foi adicionada."
        Return
    ${EndIf}
    ; $R4 = ultimo caractere do valor (0 com o valor vazio).
    StrCpy $R4 0
    ${If} $R1 > 0
        IntOp $R3 $R1 - 1
        IntOp $R3 $R3 * 2
        IntPtrOp $R3 $R7 + $R3
        System::Call '*$R3(&i2 .R4)'
    ${EndIf}
    ${If} $R1 = 0
        System::Call 'kernel32::lstrcpyW(p R7, w "$INSTDIR")'
    ${ElseIf} $R4 = 59
        ; Quem termina com `;` continua assim: `A;` vira `A;<pasta>;`, e a
        ; desinstalacao devolve `A;`. Sem entrada vazia no meio, que ferramentas
        ; do MSYS leem como diretorio corrente.
        System::Call 'kernel32::lstrcatW(p R7, w "$INSTDIR;")'
    ${Else}
        System::Call 'kernel32::lstrcatW(p R7, w ";$INSTDIR")'
    ${EndIf}
    Call WriteUserPath
    System::Free $R7
    ${If} $R0 <> 0
        StrCpy $UserPathOutcome "unchanged (write error $R0)"
        DetailPrint "PATH do usuario nao gravado (erro $R0)."
        Return
    ${EndIf}
    !insertmacro BROADCAST_ENVIRONMENT_CHANGE
    StrCpy $UserPathOutcome "added"
    DetailPrint "Pasta de instalacao adicionada ao PATH do usuario."
FunctionEnd

; Desfaz o que AddInstallDirToUserPath gravou, em qualquer posicao. Valor que nao
; se le inteiro fica como esta: a entrada que sobrar aponta para uma pasta que nao
; existe mais, o que e inofensivo; regravar um valor cortado nao seria.
Function un.RemoveInstallDirFromUserPath
    Call un.ReadUserPath
    ${If} $R6 != "ok"
        Return
    ${EndIf}
    System::Alloc $R9
    Pop $R8
    ${If} $R8 = 0
        System::Free $R7
        Return
    ${EndIf}
    Call un.UserPathWithoutInstallDir
    System::Free $R7
    ${If} $R5 = 0
        System::Free $R8
        Return
    ${EndIf}
    System::Call 'kernel32::lstrlenW(p R8) i .R1'
    ${If} $R1 = 0
        DeleteRegValue HKCU "Environment" "Path"
    ${Else}
        StrCpy $R7 $R8
        Call un.WriteUserPath
    ${EndIf}
    System::Free $R8
    !insertmacro BROADCAST_ENVIRONMENT_CHANGE
FunctionEnd

; -----------------------------------------------
; Installer Sections
; -----------------------------------------------
Section "Usage Monitor" SEC_APP
    SectionIn RO
    SetShellVarContext current

    StrCpy $UpdateStaging "$INSTDIR.new"
    StrCpy $UpdateBackup "$INSTDIR.old"

    ${If} $UpdateMode == 1
        Goto updateExtract
    ${EndIf}

    ; ---------- instalacao normal (interativa ou /S sem /UPDATE) ----------

    ; Limpar Run keys antigos (ambos os nomes ? migra??o de vers?es anteriores)
    DeleteRegValue HKCU "Software\Microsoft\Windows\CurrentVersion\Run" "${PRODUCT_NAME}"
    DeleteRegValue HKCU "Software\Microsoft\Windows\CurrentVersion\Run" "${AUTO_START_VALUE_NAME}"

    ; Create log file
    DetailPrint "Initializing installation..."
    FileOpen $0 "${LOG_FILE}" w
    FileWrite $0 "Installation started$\r$\n"
    FileWrite $0 "Install dir: $INSTDIR$\r$\n"
    FileClose $0

    SetOutPath "$INSTDIR"
    SetDetailsPrint none
    File /r "${APP_FILES_DIR}\*.*"
    SetDetailsPrint both
    Goto updateDone

    ; ---------- modo /UPDATE: extrair, entao trocar ----------
    ;
    ; A ordem e a garantia: nada destrutivo acontece antes de a arvore nova estar
    ; INTEIRA no disco. A unica janela em que a instalacao nao esta completa e a
    ; distancia entre dois Rename no mesmo volume, e a falha do segundo desfaz o
    ; primeiro. As Run keys nao sao tocadas aqui -- atualizacao silenciosa nao
    ; reimpoe escolha que o usuario desfez.
updateExtract:
    DetailPrint "Preparing update..."
    ClearErrors
    RMDir /r "$UpdateStaging"
    CreateDirectory "$UpdateStaging"
    IfErrors updateStagingFailed updateStagingReady

updateStagingFailed:
    StrCpy $R6 "staging-unavailable"
    Goto updateFailIntact

updateStagingReady:
    SetOutPath "$UpdateStaging"
    SetDetailsPrint none
    ; Sem /nonfatal de proposito: falha aqui ABORTA a instalacao, e como nada foi
    ; movido ainda, o $INSTDIR continua intacto. O .onInstFailed cobre o resto.
    File /r "${APP_FILES_DIR}\*.*"
    SetDetailsPrint both
    WriteUninstaller "$UpdateStaging\Uninstall.exe"

    ; Tirar o diretorio de trabalho de dentro do staging ANTES de mexer nele. O
    ; SetOutPath acima aponta o CWD do proprio instalador para $INSTDIR.new, e o
    ; Windows nao renomeia nem apaga o diretorio de trabalho de um processo vivo:
    ; sem esta linha o segundo Rename falha sempre, e o cenario S2 reprovava com
    ; reason=swap-failed e um $INSTDIR.new orfao que o RMDir tambem nao removia.
    SetOutPath "$TEMP"

    ; O Rename E a sonda de liveness: no Windows nao se renomeia diretorio que
    ; contem imagem de executavel em uso, entao um Rename que FUNCIONA prova que
    ; o processo saiu. Nenhum taskkill: matar o app durante a escrita do SQLite e
    ; pior que nao atualizar.
    ClearErrors
    RMDir /r "$UpdateBackup"
    StrCpy $R7 0

updateRenameLoop:
    ClearErrors
    Rename "$INSTDIR" "$UpdateBackup"
    IfErrors updateRenameRetry updateRenameOk

updateRenameRetry:
    IntOp $R7 $R7 + 1
    IntCmp $R7 30 updateStillLocked updateRenameWait updateStillLocked

updateRenameWait:
    Sleep 500
    Goto updateRenameLoop

updateStillLocked:
    StrCpy $R6 "locked"
    Goto updateFailIntact

updateRenameOk:
    ClearErrors
    Rename "$UpdateStaging" "$INSTDIR"
    IfErrors updateSwapFailed updateSwapOk

updateSwapFailed:
    ; Desfaz o primeiro Rename. A partir daqui o $INSTDIR volta a ser o que era.
    Rename "$UpdateBackup" "$INSTDIR"
    StrCpy $R6 "swap-failed"
    Goto updateFailIntact

updateFailIntact:
    RMDir /r "$UpdateStaging"
    StrCpy $R5 "failed"
    Call WriteUpdateReceipt
    DetailPrint "Update aborted ($R6); the installed version was left untouched."
    SetErrorLevel 3
    Abort

updateSwapOk:
    SetOutPath "$INSTDIR"

updateDone:

    ; Write registry for uninstaller (user-level)
    DetailPrint "Writing registry entries..."
    WriteRegStr HKCU "${PRODUCT_UNINST_KEY}" "DisplayName" "${PRODUCT_NAME}"
    WriteRegStr HKCU "${PRODUCT_UNINST_KEY}" "UninstallString" '"$INSTDIR\Uninstall.exe" /S'
    WriteRegStr HKCU "${PRODUCT_UNINST_KEY}" "DisplayIcon" "$INSTDIR\Usage Monitor.exe"
    WriteRegStr HKCU "${PRODUCT_UNINST_KEY}" "DisplayVersion" "${PRODUCT_VERSION}"
    WriteRegStr HKCU "${PRODUCT_UNINST_KEY}" "Publisher" "${PRODUCT_PUBLISHER}"
    WriteRegStr HKCU "${PRODUCT_UNINST_KEY}" "InstallLocation" "$INSTDIR"
    WriteRegDWORD HKCU "${PRODUCT_UNINST_KEY}" "NoModify" 1
    WriteRegDWORD HKCU "${PRODUCT_UNINST_KEY}" "NoRepair" 1

    DetailPrint "Adding the install folder to the user PATH..."
    Call AddInstallDirToUserPath

    ; Create uninstaller
    DetailPrint "Creating uninstaller..."
    WriteUninstaller "$INSTDIR\Uninstall.exe"

    ; Create Start Menu shortcuts
    DetailPrint "Creating Start Menu shortcuts..."
    Delete "$SMPROGRAMS\${PRODUCT_NAME}.lnk"
    RMDir /r "$SMPROGRAMS\${PRODUCT_NAME}"
    CreateShortcut "$SMPROGRAMS\${PRODUCT_NAME}.lnk" "$INSTDIR\Usage Monitor.exe" "" "$INSTDIR\Usage Monitor.exe" 0 SW_SHOWNORMAL "" "${PRODUCT_NAME}"

    ; Finalize log
    FileOpen $0 "${LOG_FILE}" a
    FileWrite $0 "User PATH: $UserPathOutcome$\r$\n"
    FileWrite $0 "Installation completed successfully!$\r$\n"
    FileClose $0

    ${If} $UpdateMode == 1
        ; Recibo ANTES do relancamento: o .onInstSuccess dispara o app novo sem
        ; bloquear, e ele le este arquivo no arranque. Escrito depois disto, o
        ; recibo perderia a corrida.
        StrCpy $R5 "success"
        StrCpy $R6 ""
        Call WriteUpdateReceipt
        ; O backup fica ate o .onInstSuccess confirmar que o app novo subiu: se o
        ; Exec falhar, e dele que a versao anterior volta.
        DetailPrint "Update applied."
    ${EndIf}

    DetailPrint "Installation complete!"
SectionEnd

Section "Desktop Shortcut" SEC_DESKTOP
    SetShellVarContext current
    ; Atalho de desktop e chave Run sao escolha do usuario. Recria-los a cada
    ; atualizacao silenciosa desfaria, sem aviso, quem os tivesse removido.
    ${If} $UpdateMode == 1
        DetailPrint "Update mode: desktop shortcut left as the user had it."
        Return
    ${EndIf}
    DetailPrint "Creating desktop shortcut..."
    CreateShortcut "$DESKTOP\${PRODUCT_NAME}.lnk" "$INSTDIR\Usage Monitor.exe" "" "$INSTDIR\Usage Monitor.exe" 0 SW_SHOWNORMAL "" "${PRODUCT_NAME}"
SectionEnd

Section "Start with Windows" SEC_AUTO_START
    SetShellVarContext current
    ${If} $UpdateMode == 1
        DetailPrint "Update mode: auto-start left as the user had it."
        Return
    ${EndIf}
    DetailPrint "Configuring auto-start..."
    ; O argumento identifica a origem do arranque no registro de diagnostico do
    ; app: o processo lancado por esta chave e o lancado pelo atalho tem o mesmo
    ; pai (o Explorer) e sem ele sao indistinguiveis. O NOME do valor continua
    ; sendo AUTO_START_VALUE_NAME -- e por ele que o app decide se a inicializacao
    ; esta ligada.
    WriteRegStr HKCU "Software\Microsoft\Windows\CurrentVersion\Run" "${AUTO_START_VALUE_NAME}" '"$INSTDIR\Usage Monitor.exe" --autostart'
SectionEnd

; -----------------------------------------------
; Section descriptions
; -----------------------------------------------
!insertmacro MUI_FUNCTION_DESCRIPTION_BEGIN
    !insertmacro MUI_DESCRIPTION_TEXT ${SEC_APP} "Usage Monitor Application"
    !insertmacro MUI_DESCRIPTION_TEXT ${SEC_DESKTOP} "Create desktop shortcut"
    !insertmacro MUI_DESCRIPTION_TEXT ${SEC_AUTO_START} "Start application with Windows"
!insertmacro MUI_FUNCTION_DESCRIPTION_END

; -----------------------------------------------
; Uninstaller Section
; -----------------------------------------------
Section "Uninstall"
    SetShellVarContext current
    ; Encerra o produto ANTES de remover os arquivos, senao o RMDir /r deixa
    ; resto para tras. Duas restricoes no comando, medidas na #88:
    ;
    ; - O nome da imagem sai de PRODUCT_NAME, e nao de um literal, pelo mesmo
    ;   motivo do taskkill de RemoveForeignInstall (#78): o desinstalador roda
    ;   dentro do roteiro de cenarios, via o ExecWait '$0 _?=' do .onInit, e com
    ;   o nome fixo uma rodada da suite mata o app instalado real de quem a
    ;   executa. Em producao o valor e identico.
    ; - /T cobre os descendentes do proprio app. E a rede de seguranca restrita
    ;   ao produto que substitui o `taskkill /F /IM java.exe` daqui: aquele
    ;   matava TODA JVM da maquina -- daemons do Gradle, IDEs, servidores locais
    ;   -- e nao matava processo nenhum do produto, porque o app instalado e um
    ;   app-image do jpackage cujo runtime/bin nao tem java.exe. Era heranca de
    ;   quando a distribuicao era um JAR.
    DetailPrint "Stopping application processes..."
    ExecWait '"$SYSDIR\taskkill.exe" /F /T /IM "${PRODUCT_NAME}.exe"' $0
    DetailPrint "${PRODUCT_NAME} killed (exit code: $0)"
    Sleep 1000

    ; Remove registry keys
    DetailPrint "Removing registry entries..."
    DeleteRegKey HKCU "${PRODUCT_UNINST_KEY}"
    DeleteRegValue HKCU "Software\Microsoft\Windows\CurrentVersion\Run" "${PRODUCT_NAME}"
    DeleteRegValue HKCU "Software\Microsoft\Windows\CurrentVersion\Run" "${AUTO_START_VALUE_NAME}"
    Call un.RemoveInstallDirFromUserPath

    ; Remove files and directories
    DetailPrint "Removing application files..."
    RMDir /r "$INSTDIR"

    ; Remove shortcuts
    DetailPrint "Removing shortcuts..."
    Delete "$DESKTOP\${PRODUCT_NAME}.lnk"
    Delete "$SMPROGRAMS\${PRODUCT_NAME}.lnk"
    RMDir /r "$SMPROGRAMS\${PRODUCT_NAME}"

    DetailPrint "Uninstallation complete!"
SectionEnd

; -----------------------------------------------
; Uninstaller Functions
; -----------------------------------------------
Function un.onInit
    SetShellVarContext current
    !insertmacro MUI_UNGETLANGUAGE
FunctionEnd


