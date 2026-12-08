# Grana

App Android pessoal de organização financeira que roda 100% no aparelho.

Um coletor grava as notificações dos apps de banco e o app transforma Pix e compras em movimentações, sem você digitar nada.

## Telas

- **Início:** gastos do mês, orçamento por categoria, parcelas da próxima fatura, olho para esconder os valores e as últimas movimentações.
- **Extrato:** tudo o que foi lido, por dia, com filtro de entradas e saídas. Toque numa saída para trocar a categoria; o app aprende pela loja.
- **Orçamento:** gasto por categoria no mês e limite de cada uma. Ao passar do limite, chega uma notificação.
- **Parcelas:** compras parceladas lidas das notificações ("em 10x") e quanto já está comprometido nos próximos 6 meses, contra a sua renda.
- **Assinaturas:** cobranças que se repetem todo mês na mesma loja, com aviso quando o preço sobe.
- **Pix ou parcelar:** diz se o desconto à vista vale mais que parcelar sem juros e deixar o dinheiro rendendo.
- **Investimentos › Carteira:** patrimônio pelas cotações do dia, evolução mês a mês, onde está o dinheiro (por classe ou instituição), suas ações contra o Ibovespa e o CDI, e cada ativo com a variação do dia.
- **Investimentos › Rebalancear:** alocação alvo por classe e onde pôr o próximo aporte para chegar perto dela sem vender.
- **Detalhe da ação:** cotação, gráfico de 1 mês a 1 ano com o seu preço médio, lucro, peso na carteira, DY e os proventos que você recebeu.
- **Investimentos › Proventos:** dividendos, JCP e rendimentos por mês nos últimos 12 meses e quem mais pagou.
- **Investimentos › Simular:** Selic, CDI, IPCA, poupança e dólar do dia, simulador de quanto rende com o imposto de renda descontado, tabela do IR e avisos das corretoras.
- **Ajustes:** digital ou senha do celular para abrir o app; acesso às notificações, o que ainda não virou movimentação e as últimas notificações guardadas.
- **Widget:** gastos do mês e investimentos na tela inicial, com o mesmo olho do app.
- **Lembrete do mês:** no dia 1, a partir das 9h, uma notificação com o resumo do mês que passou e o lembrete de importar a B3. Quem dispara é o coletor, que fica sempre ligado (no HyperOS, alarmes costumam ser cortados).

A leitura das notificações usa regras genéricas (valor em R$, palavras como "compra", "recebido", "enviado"). Notificações que não viram movimentação aparecem na tela do Coletor, e servem de exemplo para criar regras por banco.

## Privacidade

- Duas conexões, as duas só para baixar:
  - API pública do Banco Central (`api.bcb.gov.br`): Selic, CDI (do dia e o diário do último ano), IPCA, poupança e dólar (`Taxas.kt`).
  - Yahoo Finance (`query1.finance.yahoo.com`), só com a carteira na tela: cotação, gráfico e proventos por ação, e o Ibovespa (`Cotacoes.kt`). Ele recebe os códigos (PETR4), nunca quantidades nem valores.
- As notificações que o próprio Grana gera mostram só "Grana" na tela bloqueada.
- Notificações, quantidades, valores e movimentações nunca saem do celular.
- Sem backup na nuvem e sem cópia na troca de aparelho (`allowBackup=false` + `sem_backup.xml`).
- De apps que não são banco, o texto nunca é gravado: quando a notificação menciona "R$", fica só o nome do pacote, para você descobrir bancos que faltam na lista.

## Rodar

Celular com depuração USB ligada:

```sh
./gradlew assembleDebug && adb install -r app/build/outputs/apk/debug/app-debug.apk
```

No HyperOS o `./gradlew installDebug` falha com `INSTALL_FAILED_USER_RESTRICTED`; o `adb install -r` passa.

No celular, abra o Grana, toque em **Acesso às notificações** e ative o Grana.

- **Android 13 ou mais novo:** se a opção estiver cinza, vá em Informações do app → ⋮ → **Permitir configurações restritas**.
- **Xiaomi/Samsung:** tire o app da otimização de bateria e ative o início automático, senão o sistema mata o coletor.

## Atualizar os investimentos todo mês

1. Na [Área do Investidor da B3](https://www.investidor.b3.com.br), baixe em Excel:
   - a **Posição** (Minhas carteiras › Investimentos, no último dia útil do mês);
   - a **Movimentação** (Extratos › Movimentação). Na primeira vez, desde a sua primeira compra; depois, o último mês.
2. No Grana: Investimentos › Atualizar com a B3, e escolha os dois arquivos de uma vez.

Cada arquivo é reconhecido pelas colunas.

- **Posição:** a data vem do nome do arquivo (`posicao-AAAA-MM-DD…`) e importar o mesmo dia de novo substitui. Cada aba com coluna "Produto" vira uma classe; o valor sai de "Valor Atualizado" (na renda fixa, o da curva).
- **Movimentação:** o período do arquivo novo substitui o que havia nessas datas. Dela saem os proventos e o preço médio: compras e vendas ("Transferência - Liquidação"), desdobramentos e bonificações. Quando a quantidade calculada não bate com a da posição, a tela da ação avisa em vez de mostrar um preço médio errado.

Se o arquivo não for reconhecido, o app mostra só os nomes das abas e colunas, para ajustar `B3.kt`. Avenue e Binance não ficam na B3.

## Trazer os dados para o computador

```sh
adb exec-out run-as dev.grana cat files/notificacoes.jsonl > notificacoes.jsonl
```

Só funciona no build debug. Os arquivos `.jsonl` ficam fora do git (eles têm nomes e valores reais).

## Banco faltando?

A tela do Coletor lista os apps fora da lista que falaram de R$. Copie o pacote para `BANCOS` em `app/src/main/java/dev/grana/Coletor.kt`.

## Abrir direto numa tela

```sh
adb shell am start -n dev.grana/.MainActivity --es tela pix   # inicio, extrato, pix, invest, coletor
```
