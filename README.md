# Copy Shortcuts

Uma tela com atalhos nomeados: clicar em um copia o texto dele para a área de transferência.
Disponível para **Android** e **Windows**.

## Download

Baixe a versão mais recente em [Releases](https://github.com/infdeskj5/copy-shortcuts/releases/latest):

- `CopyShortcuts.apk`: Android 8.0 ou mais recente
- `CopyShortcuts.exe`: Windows 10/11 (não precisa instalar; usa o .NET Framework que já vem no Windows)

## Como usar

### Android
- Os atalhos aparecem em **grade**. **Toque** em um bloco para copiar o texto.
- **Abrir**, embaixo de cada bloco, abre o texto do atalho no navegador (se não for um link,
  faz uma pesquisa). O navegador é escolhido no editor do atalho: no início é o padrão do sistema,
  depois o último navegador escolhido.
- **Segure** um bloco para *Copiar*, *Editar*, fixar na tela inicial, *Mover* ou *Excluir*.
- Na tela inicial há dois tipos de ícone, os dois com o nome do atalho e sem abrir o app:
  - **Tela inicial: copiar** só copia o texto.
  - **Tela inicial: abrir no navegador** abre o link/texto no navegador escolhido. Ele tem
    um selo azul com o símbolo de "abrir" no canto.
- Atalhos que são **links** mostram a miniatura (ícone) do site, no app e na tela inicial.
  Ela é baixada uma vez por site e apagada quando não sobra nenhum atalho daquele site.
  Os outros atalhos usam a primeira letra do nome.
- Editar um atalho atualiza o ícone fixado; excluir desativa o ícone.
- Os 4 primeiros atalhos também aparecem ao segurar o ícone do app.
- Barra inferior, da esquerda para a direita:
  - **Atalhos por linha** (1 a 6; quanto mais por linha, menores os blocos)
  - **Seta para cima**: põe os atalhos no fundo da tela, rolando para cima
  - **Tema**: *Seguir o sistema*, *Claro* ou *Escuro*
  - **+**: novo atalho

### Windows
- **+ Novo atalho** (embaixo) cria um atalho; **clique** em um bloco para copiar.
- **Botão direito** em um bloco: *Editar*, *Mover*, *Excluir*.
- **Sempre visível** mantém a janela por cima das outras.
- **Tema ▾** escolhe entre *Seguir o sistema*, *Claro* e *Escuro* (inclusive a barra de título).
- Os atalhos ficam em `%APPDATA%\CopyShortcuts\shortcuts.json`. Para usar em modo portátil,
  coloque um `shortcuts.json` (pode ser `{}`) na mesma pasta do `.exe`.

## Tema escuro sem flash

**Android:** tudo que o sistema desenha antes do app (janela de abertura, splash, fundo da tarefa
em "recentes" e nas transições) vem do tema, não do layout. Por isso os dois temas (`values/` e
`values-night/`) têm pai da cor certa (o escuro tem pai escuro) e usam a cor de fundo do app em
`windowBackground`, `colorBackground`, `colorPrimary`/`colorPrimaryDark`, na splash e nas barras do
sistema. No Android 13+ a escolha feita no app vai para o sistema (`UiModeManager.setApplicationNightMode`),
então até a janela de abertura respeita o tema escolhido. Do 8 ao 12 a configuração é forçada na
Activity, e só a janela de abertura segue o tema do sistema.

**Windows:** a barra de título escura é aplicada antes de a janela aparecer, e a janela só fica
visível depois de pintada uma vez com as cores do tema.

## Releases (GitHub Actions)

O workflow [`Release`](.github/workflows/release.yml) compila o APK (Ubuntu) e o exe (Windows)
e publica os dois numa release com a tag `v<versionName>`:

```powershell
gh workflow run release.yml -f body="Notas da versão"
```

O APK é assinado com a chave de release, guardada nos secrets do repositório
(`ANDROID_KEYSTORE_BASE64`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`,
`ANDROID_KEY_PASSWORD`). O workflow falha se o certificado não for o das versões anteriores.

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
