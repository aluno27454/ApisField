# Arquitetura

## Visão geral

A app segue a arquitetura recomendada pela [documentação Android](https://developer.android.com/topic/architecture): **MVVM com repositórios**. Cada camada só conhece a camada imediatamente abaixo.

```
┌────────────────────────────────────────────────────────────┐
│ UI  Activities / Fragments (Views + XML + ViewBinding)     │
│      observam o StateFlow<UiState> do ViewModel             │
├────────────────────────────────────────────────────────────┤
│ ViewModel  estado do ecrã; chama repositórios em coroutines│
├────────────────────────────────────────────────────────────┤
│ Repository  decide entre API e base local; mapeia erros     │
├──────────────────────────────┬─────────────────────────────┤
│ Remote (Retrofit + OkHttp)   │ Local (Room, SharedPrefs)    │
└──────────────────────────────┴─────────────────────────────┘
        domain/  lógica pura e testável (sem Android)
        sensors/ acesso ao hardware (GPS)
```

## Pacotes

Pacote base: `pt.uptomar.dam2026.apisfield`

| Pacote | Responsabilidade |
|---|---|
| `ui.<ecrã>` | Activities, Fragments, Adapters e ViewModels de cada ecrã (`dashboard`, `apiary`, `hive`, `visits`, `alerts`, `auth`, `about`) |
| `ui.common` | Componentes partilhados: `UiState`, extensões, vistas próprias (`LineChartView`) |
| `data.remote` | `ApiService` (Retrofit), DTOs, `AuthInterceptor`, mapeamento de erros |
| `data.local` | `AppDatabase` (Room), entidades, DAOs, `SessionStore` |
| `data.sync` | `SyncWorker` (WorkManager): envia as visitas pendentes quando há rede |
| `data.repository` | Repositórios: a fonte única de dados para os ViewModels |
| `domain` | Modelos e regras: `Validators`, `Coordinates` (ler e escrever coordenadas), `HiveThresholds`, `Geo` (Haversine e apiário mais próximo) |
| `sensors` | `LocationProvider` |
| `di` | `AppContainer`: cria e partilha as dependências (DI manual) |

## Decisões

**Estado do ecrã.** Cada ViewModel expõe um `StateFlow<UiState<T>>`, onde `UiState` é uma sealed class com `Loading`, `Success(data)`, `Empty` e `Error(@StringRes message)`. O Fragment recolhe o fluxo com `repeatOnLifecycle(STARTED)` e mostra a vista certa para cada estado.

**Erros.** As chamadas à API passam por `safeApiCall` (`data/remote/SafeApiCall.kt`), que converte as exceções e os códigos HTTP num `ApiError`; cada erro tem a sua mensagem em `strings.xml`:

| Erro | Comportamento |
|---|---|
| `NoConnection` | Mostra os dados locais com o aviso "Sem ligação" |
| `Unauthorized` (401) | Termina a sessão e volta ao login |
| `Forbidden` (403) | Mostra uma mensagem de erro |
| `NotFound` (404) | Mostra uma mensagem de erro |
| `Validation` (400) | Mostra os erros por campo (vêm em `errors`, no formato `ValidationProblemDetails`) |
| `Server` (5xx) | Mostra uma mensagem de erro |
| `Conflict` (409) | Mostra a mensagem junto do campo (ex.: email já registado) |
| `InvalidResponse` | A API respondeu, mas com dados que a app não reconhece: mostra uma mensagem de erro |

Nenhuma exceção chega à UI sem tratamento.

**Offline.**
- As visitas são gravadas primeiro no Room, com o estado `PENDENTE`, e a app tenta enviá-las logo. As que ficam por enviar (sem rede) seguem com o WorkManager quando houver rede, mesmo com a app fechada; as que a API recusa ficam com `ERRO` e com a razão, para o apicultor as corrigir.
- O envio é agendado ao gravar uma visita e ao abrir a app, e pode ser pedido em **Sincronizar agora**. Se falhar, o WorkManager tenta outra vez com intervalos cada vez maiores. Gravar, enviar e apagar fazem-se um de cada vez (um `Mutex` no `VisitRepositoryImpl`), para uma visita não ser enviada duas vezes nem perder uma alteração feita a meio do envio.
- Cada visita tem um `clientId` (UUID), criado ao gravar e igual em todas as tentativas de envio; nas fotografias é o nome do ficheiro. Se a resposta da API se perder, na tentativa seguinte ela reconhece-o e devolve o que já existe (200 em vez de 201), em vez de criar uma cópia. A app envia então o que tiver mudado entretanto.
- A lista de visitas lê só do Room. As da API são lá guardadas quando chegam e juntam-se às que estão por enviar, por isso o histórico também se vê sem rede. Uma atualização nunca mexe nas que têm alterações por enviar.
- Se a sessão expirar, os dados ficam no telemóvel para quem voltar a entrar. Se entrar outra pessoa, são apagados; o ecrã de login avisa quando há visitas por enviar da conta anterior.
- Os apiários e as colmeias ficam guardados no Room, para leitura sem rede e para as visitas encontrarem o apiário mais próximo.
- O resto exige ligação.

**Injeção de dependências.** É manual, num `AppContainer` criado no `ApisFieldApp`, como no [guia oficial](https://developer.android.com/training/dependency-injection/manual). Para o tamanho da app não se justifica o Hilt, e assim as dependências ficam explícitas.

**Sensores.** A app usa o GPS (localização dos apiários e das visitas) e a câmara (fotos dos quadros). O GPS está isolado em `sensors/LocationProvider`, que pede uma única posição quando o ecrã precisa dela, em vez de seguir a localização continuamente, para não gastar bateria. A câmara usa a app de câmara do sistema (`ActivityResultContracts.TakePicture`), que escreve num ficheiro da app através de um `FileProvider`; por isso a ApisField não pede a permissão `CAMERA`. Os cálculos (distância, apiário mais próximo) ficam em `domain/`, sem dependências Android, e têm testes unitários.

**Fotografias das visitas.**
- Cada fotografia é reduzida (lado maior até 1920 px, JPEG até 2 MB) com o `ImageDecoder`, que também a põe direita e deixa de fora os dados da câmara, como a localização.
- Os ficheiros ficam em `filesDir/fotos` e o Room só guarda o caminho. As que se tiram num formulário por gravar ficam em `filesDir/rascunhos`, e não na cache, para o Android não contar as fotografias como cache. O `PhotoStore` apaga os ficheiros que já não são de nenhuma visita.
- Enviam-se depois da visita, uma a uma. Se uma falhar, a visita continua por enviar, e da vez seguinte só segue o que falta. Uma fotografia removida sem rede fica marcada no Room até a API a apagar.
- As que só estão na API são descarregadas pelo Coil, com o mesmo cliente HTTP e o mesmo token.
- Com a câmara aberta, o Android pode fechar a app. O formulário da visita guarda-se num `SavedStateHandle` e volta como estava.

**Alertas.** O `AlertRepository` guarda em memória a última lista e é a fonte única do separador Alertas e do badge da barra inferior, para os dois mostrarem sempre o mesmo. Os alertas marcados como lidos ficam registados à parte: uma lista pedida antes de marcar, que chegue depois, não os volta a pôr por ler.

**Acessibilidade.**
- O mel (`honey`) serve para fundos e pormenores. Como texto sobre fundo claro não se lê (2:1), por isso textos, ícones e contornos usam o mel escuro (`honey_text`) e os contornos neutros o `outline`. O `ContrastTest` confirma os mínimos das [WCAG 2.1](https://www.w3.org/TR/WCAG21/#contrast-minimum): 4,5:1 para texto e 3:1 para contornos.
- Nada é dito só com a cor: o estado de uma colmeia tem sempre o texto ao lado e a gravidade de um alerta, que se vê na cor do ícone, é dita pelo TalkBack.
- A app só tem modo claro, mas a toolbar é escura. O `enableEdgeToEdgeWithVisibleIcons` (`ui/common/SystemBars.kt`) escolhe a cor dos ícones das barras do sistema pelo que está por baixo, e não pelo modo do telemóvel.

**Apiários.** O GPS do telemóvel tem 5 a 15 m de erro e as colmeias de um apiário estão a 1–2 m umas das outras, por isso a localização é guardada no apiário e não em cada colmeia. Nas visitas, o GPS identifica o apiário e o apicultor escolhe a colmeia:
- Ao abrir uma visita nova, a app pede uma posição e compara-a com os apiários guardados no Room que têm colmeias (`Geo.nearestApiary`), por isso funciona sem rede. A 100 m ou menos, o apiário fica escolhido; mais longe, escolhe-se à mão.
- O que o apicultor já tiver escolhido não é trocado, a não ser que ele toque em "Usar a minha localização".
- A posição só fica gravada na visita se, ao gravar, o apicultor estiver a 100 m ou menos do apiário escolhido. Quem a regista mais tarde, em casa, não deixa lá a morada.
- Uma posição com mais de 100 m de erro (a localização aproximada do Android anda pelos 2 km) não serve para escolher o apiário nem fica gravada.
- A permissão só é pedida quando se toca no botão. Sem ela, tudo o resto do formulário funciona.

## Bibliotecas e código de terceiros

As regras da UC permitem bibliotecas, desde que sejam justificadas, que se saiba o que fazem e como se faria sem elas, e que estejam referenciadas. Esta lista é a mesma que aparece no ecrã **Sobre**.

| Biblioteca | Origem | Porquê | Alternativa sem biblioteca |
|---|---|---|---|
| AndroidX Core, AppCompat, Activity, ConstraintLayout | [developer.android.com/jetpack/androidx](https://developer.android.com/jetpack/androidx) | Base do template das aulas | — |
| Material Components | [github.com/material-components](https://github.com/material-components/material-components-android) | Componentes visuais (bottom nav, cartões, campos de texto) | Estilos próprios |
| AndroidX Lifecycle (ViewModel) | [developer.android.com/jetpack/androidx/releases/lifecycle](https://developer.android.com/jetpack/androidx/releases/lifecycle) | O estado sobrevive a rotações | `onSaveInstanceState` |
| AndroidX Navigation | [developer.android.com/guide/navigation](https://developer.android.com/guide/navigation) | Navegação da bottom nav | `FragmentManager.replace` |
| Kotlin Coroutines | [github.com/Kotlin/kotlinx.coroutines](https://github.com/Kotlin/kotlinx.coroutines) | Rede e base de dados fora da thread principal | `Executor` + `Handler` |
| Retrofit + Gson converter | [square.github.io/retrofit](https://square.github.io/retrofit/) | Cliente REST declarativo | `HttpURLConnection` + `org.json` |
| OkHttp + logging-interceptor | [square.github.io/okhttp](https://square.github.io/okhttp/) | Token em todos os pedidos, logs em debug | `HttpURLConnection.setRequestProperty` |
| Room | [developer.android.com/training/data-storage/room](https://developer.android.com/training/data-storage/room) | Base de dados local com verificação de SQL na compilação | `SQLiteOpenHelper` |
| KSP (Kotlin Symbol Processing) | [github.com/google/ksp](https://github.com/google/ksp) | Gera, durante a compilação, o código do Room a partir das anotações; não entra no APK | Escrever à mão as consultas e as conversões que o Room gera |
| WorkManager | [developer.android.com/topic/libraries/architecture/workmanager](https://developer.android.com/topic/libraries/architecture/workmanager) | Envio garantido das visitas pendentes | `ConnectivityManager.NetworkCallback` |
| Coil | [coil-kt.github.io/coil](https://coil-kt.github.io/coil/) | Carregar e reduzir fotos | `BitmapFactory` com `inSampleSize` |
| Play Services Location | [developers.google.com/android/guides/setup](https://developers.google.com/android/guides/setup) | Localização precisa com pouco gasto de bateria | `LocationManager` |
| Material Icons | [fonts.google.com/icons](https://fonts.google.com/icons) | Ícones (Asset Studio) | — |

**Feito à mão:**
- o gráfico de 7 dias (`Canvas`);
- a distância Haversine e a procura do apiário mais próximo;
- as validações dos formulários.

**Não usado (proibido pelas regras):** Firebase e serviços equivalentes.
