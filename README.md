<p align="center">
  <img src="docs/logo-preview.svg" width="140" alt="Logo do Monitor USB">
</p>

<h1 align="center">Monitor USB</h1>

<p align="center">
  Transforme o celular em <b>monitor</b> para placas de captura USB.<br>
  Gratuito, sem anúncios e sem cadastro.
</p>

<p align="center">
  <a href="https://github.com/WesllenSF/monitor-usb/raw/main/APK/MonitorUSB.apk">
    <img src="https://img.shields.io/badge/BAIXAR%20APP-Android%207%2B-3DDC84?style=for-the-badge&logo=android&logoColor=white" alt="Baixar o app" height="56">
  </a>
  &nbsp;
  <a href="https://livepix.gg/wesllensf">
    <img src="https://img.shields.io/badge/APOIAR%20O%20PROJETO-Pix-FF5252?style=for-the-badge&logo=pix&logoColor=white" alt="Apoiar o projeto" height="56">
  </a>
</p>

<p align="center"><sub>Versão 1.0 · cerca de 10 MB · toque no botão acima direto pelo celular</sub></p>

---

## 📲 Como instalar (só com o celular)

1. **Toque no botão "Baixar app"** acima. O download começa na hora.
2. Quando terminar, **toque na notificação do download** (ou abra o arquivo `MonitorUSB.apk` em *Downloads*).
3. Se o Android avisar que não pode instalar apps desta fonte, toque em **Configurações**,
   ative **"Permitir desta fonte"** e volte.
4. Toque em **Instalar**. Se aparecer um aviso do Play Protect, toque em
   **"Mais detalhes" → "Instalar mesmo assim"** (o app não está na Play Store, por isso o aviso).
5. Pronto! Abra o **Monitor USB**.

## 🎥 Como usar

1. Ligue a placa de captura no celular com um **adaptador USB OTG** (USB‑C ou micro‑USB).
2. O app mostra a placa em **"Escolher dispositivo para exibir"**. Toque nela.
3. Permita o acesso quando o Android perguntar. A imagem aparece em **tela cheia**.
4. Para **sair ou trocar de monitor**, toque e segure na tela (ou use o botão voltar).

Sem placa conectada, o app mostra **"Nenhum monitor identificado"**.

### O que é preciso

- Android **7.0** ou mais novo
- Celular com **USB OTG** (a maioria dos aparelhos atuais tem)
- Placa de captura **UVC** — praticamente todas as placas HDMI → USB comuns são

---

## 💚 Gratuito para sempre

O Monitor USB é **gratuito para todo mundo**. Você pode usar, instalar em quantos aparelhos
quiser e compartilhar com quem precisar.

**Não é permitido vender o app nem ganhar dinheiro com ele** — por exemplo, cobrar pelo
download, revender, colocar anúncios em cópias ou incluí-lo em produto ou serviço pago.
Veja a [licença](#-licença).

## 🙌 Como ajudar

O app é e continua gratuito. Se ele foi útil para você, existem três formas de ajudar —
escolha a que puder.

### 1. Com uma contribuição (Pix)

Qualquer valor ajuda a manter o projeto, comprar placas de captura para testes e lançar
novas versões. A contribuição é **voluntária** e não libera nenhum recurso extra: o app é
igual para todo mundo.

<table>
  <tr>
    <td align="center">
      <a href="https://livepix.gg/wesllensf">
        <img src="docs/apoie-qrcode.svg" width="200" alt="QR code para contribuir pelo LivePix">
      </a>
    </td>
    <td>
      <b>Pelo celular:</b> toque no link<br>
      👉 <a href="https://livepix.gg/wesllensf"><b>livepix.gg/wesllensf</b></a><br><br>
      <b>Pelo computador:</b> aponte a câmera do celular para o QR code ao lado.<br><br>
      Na página, escolha o valor e pague com <b>Pix</b>.
    </td>
  </tr>
</table>

### 2. Sem gastar nada

- ⭐ Dê uma **estrela** no repositório (botão *Star* no topo da página).
- 📤 **Compartilhe** o app com quem usa placa de captura: streamers, igrejas, escolas, técnicos.
- 🐞 Achou um problema ou tem uma ideia? Abra uma [issue](https://github.com/WesllenSF/monitor-usb/issues).
- 🎥 Testou com uma placa diferente? Conte nas [issues](https://github.com/WesllenSF/monitor-usb/issues)
  o modelo e se funcionou — isso ajuda outras pessoas.

### 3. Com código

Faça um *fork*, crie sua melhoria e abra um *pull request*. Toda ajuda é bem-vinda.

### Compilar o projeto

Requer JDK 17 e o Android SDK (plataforma 34).

```bash
./gradlew assembleDebug        # APK de teste em app/build/outputs/apk/debug/
```

Para gerar um APK de release assinado, crie **a sua própria chave** e um
`keystore.properties` na raiz (os dois ficam fora do git):

```properties
storeFile=../release.jks
storePassword=<sua-senha>
keyAlias=<seu-alias>
keyPassword=<sua-senha>
```

```bash
./gradlew assembleRelease      # app/build/outputs/apk/release/app-release.apk
```

O acesso à placa é feito sem root, pela biblioteca
[UVCAndroid](https://github.com/shiyinghan/UVCAndroid).

---

## 📄 Licença

[PolyForm Noncommercial 1.0.0](LICENSE.md) — em resumo:

| ✅ Pode | ❌ Não pode |
|---|---|
| Usar de graça, pessoalmente ou em escola, ONG, igreja, órgão público | Vender o app ou cópias dele |
| Estudar e modificar o código | Usar em produto ou serviço pago |
| Compartilhar o app e suas melhorias, sem cobrar | Ganhar dinheiro com o app de qualquer forma |

Quem compartilhar o app ou uma versão modificada deve manter o aviso de licença e de autoria.

### Terceiros

- [UVCAndroid](https://github.com/shiyinghan/UVCAndroid) — Apache License 2.0
  (inclui libuvc, libusb e libjpeg-turbo, cada uma com sua própria licença).
