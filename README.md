# Лабораторна робота №2. Аналіз структури транзакцій Bitcoin. Програмна реалізація примітивів блок і транзакція

Дисципліна: «Технології блокчейн та криптовалютні операційні платформи».

Звіт: [`report/Звіт_ЛР2.docx`](report/Звіт_ЛР2.docx) · [`report/Звіт_ЛР2.pdf`](report/Звіт_ЛР2.pdf)

## Що реалізовано

Java 8, без зовнішніх залежностей (лише JDK: `MessageDigest`, `KeyPairGenerator`, `Signature`).

| Клас | Призначення |
|---|---|
| `lab2.core.Transaction` | вхідна адреса, виходи, сума, комісія, часова мітка, `txHash` (SHA256d), підпис ECDSA; `calculateHash()`, `sign()`, `verifyHash()`, `verifySignature()`, `validate()`, `toJson()` |
| `lab2.core.Block` | version, prevHash, merkleRoot, timestamp, difficultyTarget (nBits), nonce, транзакції, дерево Меркла, підпис майнера; 80-байтний заголовок Bitcoin, `calculateHash()`, `mine()` (Proof-of-Work), `validate()` |
| `lab2.core.MerkleTree` | дерево Меркла за правилами Bitcoin, корінь, докази належності |
| `lab2.core.Blockchain` | `List<Block>`, `mineBlock()`, `addBlock()`, `getLatestBlock()`, `getBlock()`, `validateChain()`, баланси |
| `lab2.crypto.Wallet` | ключі secp256k1, адреса P2PKH (Base58Check), підпис `SHA256withECDSA` |
| `lab2.crypto.SignedMessage` | підписане повідомлення у форматі JSON з методичних вказівок |
| `lab2.crypto.Ripemd160`, `Base58`, `Secp256k1` | RIPEMD-160, Base58Check, арифметика кривої `K = k × G` (власна реалізація) |
| `lab2.bitcoin.RawTransaction`, `Script` | розбір реальних транзакцій і скриптів Bitcoin |

Сумісність з Bitcoin перевірено на реальних даних: геші заголовків генезис-блоку та блоку №900 000, Merkle root з 1 562 txid блоку №900 000, txid реальної транзакції `c5908e04…1c8c`, адреса для ключа з методичних вказівок (`1J7mdg5rbQyUHENYdx39WVWK7fsLpEoXZy`).

## Запуск

Потрібен JDK 8–15 (у JDK 16+ крива secp256k1 вилучена зі стандартного провайдера SunEC).

```bash
./run.sh test                    # 49 модульних тестів
./run.sh demo                    # демонстрація: ланцюг із 4 блоків, верифікація, спроби підробки
./run.sh demo data/chain.json    # те саме + експорт ланцюга в JSON
```

Результати запуску: [`docs/demo_output.txt`](docs/demo_output.txt), [`docs/test_output.txt`](docs/test_output.txt).

## Звіт

```bash
python3 -m venv .venv && .venv/bin/pip install matplotlib python-docx
.venv/bin/python tools/figures.py        # схеми → figures/
.venv/bin/python tools/build_report.py   # звіт → report/Звіт_ЛР2.docx
tools/export_pdf.sh                      # PDF через Pages (macOS)
```

![Ланцюг блоків](figures/chain.png)
