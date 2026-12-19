# Como contribuir

Este documento define como trabalhamos no repositório. O objetivo é que qualquer pessoa consiga perceber o histórico e continuar o trabalho.

## Fluxo de trabalho

1. **Issue primeiro.** Todo o trabalho começa numa issue, com contexto, critérios de aceitação e uma pessoa atribuída.
2. **Branch a partir de `main`**, com o número da issue:
   - `feat/12-formulario-visita`: funcionalidade nova
   - `fix/31-crash-sem-gps`: correção de erro
   - `refactor/…`, `test/…`, `docs/…`, `chore/…`: o resto
3. **Commits pequenos**, cada um com uma única intenção (ver abaixo).
4. **Pull request** para `main`, preenchendo o template. Na descrição, escrever `Closes #<n.º>` para fechar a issue automaticamente.
5. **Revisão:** o outro membro do grupo revê o PR. O CI tem de passar.
6. **Merge commit.** O PR entra na `main` com um merge commit (o GitHub só permite este tipo de merge), para os commits de cada branch ficarem no histórico.
7. **Apagar a branch.** Depois do merge, a branch é apagada (botão **Delete branch** no PR, ou `gh pr merge N --merge --delete-branch`). Os commits não se perdem: ficam no histórico da `main` através do merge commit, e o PR continua a mostrar o trabalho feito.

Para trazer para uma branch as alterações que entretanto entraram na `main` (por exemplo, quando o GitHub indica que a branch está desatualizada), faz-se merge da `main` na branch, e não rebase:

```
git switch feat/12-formulario-visita
git fetch origin
git merge origin/main
git push
```

Ninguém faz push direto para `main`.

## Mensagens de commit

Seguimos o formato [Conventional Commits](https://www.conventionalcommits.org/pt-br/v1.0.0/), escrito em português:

```
<tipo>(<âmbito>): <descrição no imperativo, minúsculas, sem ponto final>

[corpo opcional: o porquê da alteração]
```

| Tipo | Quando usar |
|---|---|
| `feat` | Funcionalidade nova |
| `fix` | Correção de erro |
| `refactor` | Alteração interna sem mudar o comportamento |
| `test` | Testes |
| `docs` | Documentação |
| `style` | Formatação |
| `chore` | Build, CI, dependências |

Âmbitos mais usados: `painel`, `apiarios`, `colmeias`, `visitas`, `alertas`, `sobre`, `auth`, `rede`, `dados`, `ui`, `ci`.

Exemplo: `feat(visitas): pré-selecionar a colmeia mais próxima por GPS`

## Estilo de código

- Seguir as [convenções de código do Kotlin](https://kotlinlang.org/docs/coding-conventions.html). A formatação está definida no `.editorconfig`: antes de cada commit, usar **Code → Reformat Code** no Android Studio.
- **Comentários obrigatórios:**
  - KDoc (`/** … */`) em todas as classes e funções públicas;
  - comentários de linha onde a lógica não for óbvia (fórmulas, limiares, casos especiais).
  - Os comentários explicam o *porquê*, não repetem o código.
- **Código de terceiros:** quando se usar uma biblioteca ou um excerto de código de outra origem, pôr um comentário com a origem (URL) junto do código e acrescentá-la ao ecrã **Sobre** e a [docs/ARQUITETURA.md](docs/ARQUITETURA.md). É uma regra da UC: código sem referência é considerado plágio.
- **Textos:** nenhum texto visível ao utilizador fica no código. Vão todos para `res/values/strings.xml`, em português europeu (AO90), tratando o utilizador por "tu".
- **Nomes:**
  - no código, tudo em inglês: classes, funções, variáveis, pacotes, testes, layouts, ícones, IDs e nomes das strings. Em português ficam os comentários, os textos da app, os commits e a documentação;
  - exceção: o que a base de dados local grava mantém o nome em português, porque mudá-lo obriga a subir a versão do Room. São as tabelas (`apiarios`, `colmeias`, `visitas`, `fotos_visita`) e os valores de `SyncState`, `BroodLevel` e `Temperament`;
  - classes em `PascalCase`, funções e variáveis em `camelCase`, constantes em `UPPER_SNAKE_CASE`;
  - layouts com o tipo primeiro: `activity_login.xml`, `fragment_dashboard.xml`, `item_hive.xml`;
  - IDs de views em `camelCase` (`btnSave`, `etNotes`).

## Antes de abrir um PR

- [ ] `./gradlew lint test assembleDebug` passa sem erros
- [ ] Testado num dispositivo ou emulador (GPS e câmara de preferência num dispositivo real)
- [ ] Sem textos no código; strings novas em `strings.xml`
- [ ] KDoc e comentários nas partes novas
- [ ] Bibliotecas novas justificadas e referenciadas (Sobre + ARQUITETURA.md)

## Revisão

Quem revê confirma que:

- o código cumpre os critérios de aceitação da issue;
- percebe o código ao ponto de o conseguir explicar na defesa;
- os erros são tratados e há validação nos formulários.

Os comentários de revisão são sugestões concretas. Quem abriu o PR responde a cada um ou resolve-o.
