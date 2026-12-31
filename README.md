# Copy Shortcuts

Uma tela com atalhos nomeados: clicar em um copia o texto dele para a área de transferência.
Disponível para **Android** e **Windows**.

## Download

Baixe a versão mais recente em [Releases](https://github.com/infdeskj5/copy-shortcuts/releases/latest):

- `CopyShortcuts.apk`: Android 8.0 ou mais recente
- `CopyShortcuts.exe`: Windows 10/11 (não precisa instalar; usa o .NET Framework que já vem no Windows)

## Como usar

### Android
- **+ Novo** cria um atalho (nome + texto).
- **Toque** em um atalho para copiar o texto.
- **Segure** (ou toque em ⋮) para *Editar*, *Mover*, *Excluir* ou **Adicionar à tela inicial**.
- O atalho fixado na tela inicial ganha o nome do atalho e um ícone com a primeira letra.
  Tocar nele **só copia o texto**, sem abrir o app.
- Editar um atalho atualiza o ícone fixado; excluir desativa o ícone.
- Os 4 primeiros atalhos também aparecem ao segurar o ícone do app.

### Windows
- **+ Novo atalho** cria um atalho; **clique** em um bloco para copiar.
- **Botão direito** em um bloco: *Editar*, *Mover*, *Excluir*.
- **Sempre visível** mantém a janela por cima das outras.
- Os atalhos ficam em `%APPDATA%\CopyShortcuts\shortcuts.json`. Para usar em modo portátil,
  coloque um `shortcuts.json` (pode ser `{}`) na mesma pasta do `.exe`.

## Compilar

### Windows
```powershell
powershell -ExecutionPolicy Bypass -File windows\build.ps1   # gera windows\dist\CopyShortcuts.exe
```
Usa o `csc.exe` do .NET Framework 4.x (`%WINDIR%\Microsoft.NET\Framework64\v4.0.30319`), sem SDK extra.

### Android
Requer JDK 17+ (o `jbr` do Android Studio serve) e o Android SDK 36 (build-tools 36.0.0).

```powershell
cd android
$env:JAVA_HOME = 'C:\Program Files\Android\Android Studio\jbr'
.\gradlew assembleRelease   # gera app\build\outputs\apk\release\app-release.apk
```

Para assinar o release, crie `android/keystore.properties` (fica fora do git):

```properties
storeFile=C:/caminho/para/release.jks
storePassword=...
keyAlias=...
keyPassword=...
```
Sem esse arquivo, o build gera um APK de release sem assinatura.

O ícone do Windows (`windows/icon.ico`) é gerado por `python tools/make_icon.py`.
