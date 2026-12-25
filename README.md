# NEXPLAY
Player de vídeo e música para Android com bolinha flutuante. Kotlin, leve, código aberto, sem anúncios próprios.

## Instalar
Abra **Releases**, baixe `NEXPLAY.apk` e instale (Android 10+).

## Chave da YouTube Data API v3
1. Acesse https://console.cloud.google.com e crie um projeto.
2. Ative **YouTube Data API v3**.
3. Em **Credenciais**, crie uma **chave de API** e restrinja-a à YouTube Data API v3.
4. No app: ⚙ → cole a chave → **Salvar chave**.

A chave fica só no aparelho. Nunca a coloque no código.

## Compilar
Cada envio para `main` gera um APK via GitHub Actions. Localmente: `gradle assembleDebug` (JDK 17, Android SDK 35, Gradle 8.11).

## Estrutura (`app/src/main/java/app/nexplay`)
`core` preferências, API, cache e histórico · `ui` telas · `media` Media3 (MediaSessionService) · `overlay` bolinha e mini player · `video` player IFrame oficial.

## Bolinha
Modo Normal: menu "Para você" e Picture-in-Picture. Modo Música: player com capa, progresso e busca (arquivos do aparelho e [Audius](https://audius.co)).

## Limites da plataforma
- A resolução do vídeo é escolhida pelo YouTube; o player não permite fixá-la.
- Vídeo do YouTube não toca escondido nem com a tela apagada, e os anúncios dele não são removidos.
- Modo Música toca arquivos do aparelho e links próprios; busca online usa o Audius; o YouTube abre no app oficial.
