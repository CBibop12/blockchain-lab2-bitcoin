"""Генерація звіту з лабораторної роботи №2 (DOCX).

Дані: docs/demo_output.txt і docs/test_output.txt (вивід ./run.sh demo / test),
data/chain.json (експорт ланцюга), data/real_tx.json (транзакція з mempool.space),
фрагменти коду — безпосередньо з src/main/java.
"""

from __future__ import annotations

import json
import re
from pathlib import Path

from docx.shared import Pt

from docx_report import Report, title_page

ROOT = Path(__file__).resolve().parent.parent
DOCS, DATA, FIG, SRC = ROOT / "docs", ROOT / "data", ROOT / "figures", ROOT / "src" / "main" / "java" / "lab2"
OUT = ROOT / "report" / "Звіт_ЛР2.docx"
REPO_URL = "https://github.com/CBibop12/blockchain-lab2-bitcoin"
TOPIC = "Аналіз структури транзакцій Bitcoin. Програмна реалізація примітивів блок і транзакція"


# --------------------------------------------------------------------------
# Дані
# --------------------------------------------------------------------------

def demo_sections() -> dict[str, str]:
    text = (DOCS / "demo_output.txt").read_text()
    parts = re.split(r"^=== (\d+)\. .*? ===$", text, flags=re.M)
    return {parts[i]: parts[i + 1].strip("\n") for i in range(1, len(parts), 2)}


def test_results() -> tuple[list[tuple[str, list[str]]], str]:
    text = (DOCS / "test_output.txt").read_text()
    groups, current = [], None
    for line in text.splitlines():
        if re.match(r"^[A-Za-z]+Test$", line):
            current = (line, [])
            groups.append(current)
        elif line.strip().startswith("[OK]") or line.strip().startswith("[FAIL]"):
            current[1].append(line.strip())
    summary = [l for l in text.splitlines() if l.startswith("Пройдено")][0]
    return groups, summary


def extract_java(file: str, signature: str) -> str:
    """Вирізає з Java-файлу метод/конструктор за початком сигнатури (разом з Javadoc)."""
    lines = (SRC / file).read_text().splitlines()
    start = next(i for i, l in enumerate(lines) if signature in l)
    doc = start
    while doc > 0 and lines[doc - 1].strip().startswith(("/**", "*", "*/")):
        doc -= 1
    depth, end = 0, start
    for i in range(start, len(lines)):
        depth += lines[i].count("{") - lines[i].count("}")
        if depth == 0 and "{" in "".join(lines[start:i + 1]):
            end = i
            break
    block = lines[doc:end + 1]
    indent = min(len(l) - len(l.lstrip()) for l in block if l.strip())
    return "\n".join(l[indent:] for l in block)


def sat(v: int) -> str:
    return f"{v / 1e8:.8f}".replace(".", ",") + " BTC"


def num(v) -> str:
    return f"{int(v):,}".replace(",", " ")


# --------------------------------------------------------------------------
# Зміст
# --------------------------------------------------------------------------

def goal(r: Report):
    r.h1("Мета роботи")
    r.p("Ознайомитись зі структурою транзакцій Bitcoin. Розробити програмну реалізацію "
        "примітивів «блок» і «транзакція» мовою програмування Java: клас транзакції з "
        "гешуванням і цифровим підписом ECDSA, клас блоку з деревом Меркла, майнінгом "
        "Proof-of-Work і верифікацією, а також клас блокчейну, та провести їх тестування.")
    r.p("Програму написано мовою Java 8 без зовнішніх залежностей: гешування виконується "
        "класом java.security.MessageDigest, генерація ключів і цифровий підпис — класами "
        "KeyPairGenerator і Signature з Java Cryptography Architecture (крива secp256k1, "
        "алгоритм SHA256withECDSA). Алгоритм RIPEMD-160 та кодування Base58Check, яких немає "
        "у стандартній бібліотеці, реалізовано самостійно. Код, тести, результати запуску й "
        f"цей звіт розміщено в репозиторії {REPO_URL}.")


def task_analysis(r: Report, demo: dict):
    tx = json.loads((DATA / "real_tx.json").read_text())
    vin = tx["vin"][0]
    total_out = sum(o["value"] for o in tx["vout"])
    vsize = tx["weight"] / 4

    r.h1("Хід роботи", new_page=False)
    r.h2("1. Аналіз структури транзакцій Bitcoin")
    r.p("Транзакція Bitcoin переносить кошти з виходів попередніх транзакцій на нові виходи. "
        "Кожен вхід містить посилання (outpoint) на невитрачений вихід (UTXO) — txid попередньої "
        "транзакції та номер виходу — і скрипт розблокування scriptSig з цифровим підписом. "
        "Кожен вихід містить суму в сатоші (1 BTC = 10⁸ сатоші) і скрипт блокування "
        "scriptPubKey, що визначає умову подальшої витрати. Балансів рахунків у мережі немає: "
        "баланс гаманця — це сума належних йому UTXO. Різниця між сумою входів і сумою "
        "виходів є комісією майнера; перша транзакція блоку (coinbase) не має входів і створює "
        "нові монети.")
    r.p("Для аналізу обрано другу транзакцію блоку №900 000, досліджуваного в "
        "лабораторній роботі №1. Її «сиру» серіалізацію отримано через API mempool.space і "
        "розібрано класом RawTransaction власної реалізації. Призначення полів наведено в "
        "таблиці 1, виходи — у таблиці 2.")
    rows = [
        ("txid", "32 байти", tx["txid"], "Ідентифікатор транзакції: SHA256d серіалізації (без witness)."),
        ("version", "4 байти", str(tx["version"]), "Версія формату транзакції (2 — підтримка відносних таймлоків, BIP 68)."),
        ("input count", "VarInt", str(len(tx["vin"])), "Кількість входів."),
        ("outpoint", "32 + 4 байти", f"{vin['txid'][:16]}…:{vin['vout']}",
         "Посилання на витрачуваний вихід: txid попередньої транзакції та номер виходу."),
        ("scriptSig", f"{len(vin['scriptsig']) // 2} байт", "<підпис 71 байт> <ключ 33 байти>",
         "Скрипт розблокування P2PKH: DER-підпис ECDSA з типом SIGHASH_ALL і відкритий ключ відправника."),
        ("sequence", "4 байти", f"0x{vin['sequence']:08x}", "Номер послідовності (0xffffffff — без RBF і таймлоків)."),
        ("output count", "VarInt", str(len(tx["vout"])), "Кількість виходів."),
        ("value", "8 байт", "див. таблицю 2", "Сума виходу в сатоші."),
        ("scriptPubKey", "змінний", "P2PKH / P2WPKH", "Скрипт блокування — умова, за якої вихід можна витратити."),
        ("locktime", "4 байти", str(tx["locktime"]), "Найраніший блок/час включення (0 — без обмеження)."),
        ("size / weight", "—", f"{tx['size']} байт / {tx['weight']} WU", "Розмір серіалізації та вага (BIP 141); vsize = вага / 4."),
        ("fee", "обчислюється", f"{num(tx['fee'])} сат.",
         f"{sat(vin['prevout']['value'])} − {sat(total_out)}; ставка {tx['fee'] / vsize:.2f} сат/vB.".replace(".", ",", 1)),
    ]
    r.table(["Поле", "Розмір", "Значення", "Опис"], rows, [2.6, 2.2, 4.4, 7.3],
            "Структура транзакції c5908e04…1c8c", font_size=10, mono_cols=(2,))
    out_rows = []
    for i, o in enumerate(tx["vout"]):
        kind = {"p2pkh": "P2PKH", "v0_p2wpkh": "P2WPKH"}.get(o["scriptpubkey_type"], o["scriptpubkey_type"])
        out_rows.append((str(i), sat(o["value"]), kind, o["scriptpubkey_address"]))
    r.table(["№", "Сума", "Тип", "Адреса отримувача"], out_rows, [1.0, 3.8, 2.2, 9.5],
            "Виходи транзакції c5908e04…1c8c", font_size=9, mono_cols=(3,))
    r.p("Розбір показав, що транзакція має формат legacy (без witness), тому її txid дорівнює "
        "SHA256d від усієї серіалізації; обчислене програмою значення збіглося з txid в "
        "експлорері. Відкритий ключ зі scriptSig після HASH160 = RIPEMD160(SHA256(K)) і "
        f"кодування Base58Check дає адресу {vin['prevout']['scriptpubkey_address']} — саме ту, "
        "на яку був заблокований витрачуваний вихід. Так працює схема P2PKH: вихід можна "
        "витратити, лише пред'явивши відкритий ключ із заданим гешем і дійсний підпис "
        "відповідним приватним ключем. Один вхід розподілено на 8 виходів (чотири P2PKH і "
        "чотири SegWit P2WPKH) — типова виплата пулу або біржі кільком отримувачам.")
    r.p("Ланцюжок «приватний ключ → відкритий ключ → адреса» перевірено на ключі з "
        "методичних вказівок. Відкритий ключ обчислено як K = k × G власною реалізацією "
        "арифметики кривої secp256k1, далі — гешування і Base58Check:", keep_next=True)
    r.code(demo["1"], size=8)
    r.p("Отримана адреса 1J7mdg5rbQyUHENYdx39WVWK7fsLpEoXZy (і адреса 1424C2F4bC9JidNjjTUZCbUxv6Sa1Mt62x "
        "для нестислого ключа) збігається з еталонними значеннями для цього ключа з книги "
        "A. Antonopoulos «Mastering Bitcoin».")


def task_architecture(r: Report):
    r.h2("2. Архітектура програмної реалізації")
    r.p("Програму поділено на пакети за призначенням (таблиця 3). Взаємозв'язки основних "
        "класів показано на рисунку 1.")
    rows = [
        ("lab2.core", "Transaction, TxOutput, MerkleTree, Block, Blockchain",
         "Примітиви блокчейну: транзакція, дерево Меркла, блок, ланцюг блоків."),
        ("lab2.crypto", "Wallet, SignedMessage, Hashing, Ripemd160, Base58, Secp256k1, Hex",
         "Ключі, адреси, підпис ECDSA у форматі JSON, геш-функції, арифметика кривої."),
        ("lab2.bitcoin", "RawTransaction, Script", "Розбір реальних транзакцій і скриптів Bitcoin."),
        ("lab2.util", "Json, Btc", "Серіалізація JSON, перетворення сатоші ⇄ BTC."),
        ("lab2 (тести)", "TestRunner і 7 тестових класів", "Модульні тести (49 тестів)."),
    ]
    r.table(["Пакет", "Класи", "Призначення"], rows, [2.8, 6.5, 7.2], "Структура програми", font_size=11)
    r.figure("classes.png", "Діаграма основних класів програми", width_cm=16.5)


def task_transaction(r: Report, demo: dict):
    r.h2("3. Клас Transaction")
    r.p("Клас Transaction (пакет lab2.core) представляє переказ коштів з адреси відправника "
        "на одну або кілька адрес отримувачів. Поля класу наведено в таблиці 4.")
    rows = [
        ("inputAddress", "String", "Вхідна адреса відправника (для coinbase — «COINBASE»)."),
        ("outputs", "List<TxOutput>", "Виходи: адреса отримувача та сума в сатоші."),
        ("amount", "long", "Сума переказу = сума всіх виходів."),
        ("fee", "long", "Комісія майнеру."),
        ("txTimestamp", "long", "Часова мітка створення транзакції (мс)."),
        ("memo", "String", "Довільні дані (у coinbase — висота блоку, аналог BIP 34)."),
        ("txHash", "String", "Геш транзакції: SHA256d(дані) у зворотному порядку байтів, як txid у Bitcoin."),
        ("senderPublicKey", "String", "Відкритий ключ відправника (X.509, Base64) для перевірки підпису."),
        ("signature", "String", "Цифровий підпис ECDSA (DER, Base64) над txHash."),
    ]
    r.table(["Поле", "Тип", "Опис"], rows, [3.6, 3.4, 9.5], "Поля класу Transaction", font_size=11)
    r.p("Клас має конструктори для довільної транзакції та фабричні методи transfer() і "
        "coinbase(), гетери й сетери для всіх полів і метод toString(). Основні методи:")
    for t in ("**serialize()** — канонічне подання всіх полів, крім txHash і signature, у JSON;",
              "**calculateHash()** — SHA256(SHA256(serialize())), результат у шістнадцятковому вигляді;",
              "**sign(Wallet)** — перевіряє, що адреса гаманця дорівнює inputAddress, записує відкритий "
              "ключ, перераховує txHash і підписує його алгоритмом SHA256withECDSA;",
              "**verifyHash()** — порівнює збережений txHash із перерахованим, тобто виявляє будь-яку "
              "зміну даних після підпису;",
              "**verifySignature()** — відновлює відкритий ключ, перевіряє, що HASH160 цього ключа "
              "дає адресу відправника, і перевіряє підпис над txHash (coinbase не має підпису);",
              "**validate() / isValid()** — повна перевірка: додатні суми виходів, amount = сума "
              "виходів, невід'ємна комісія, коректні геш і підпис;",
              "**toJson()** — представлення транзакції у JSON."):
        r.bullet(t)
    r.p("Підпис ставиться саме на txHash, тому зловмисник не може змінити транзакцію непомітно: "
        "якщо змінити дані без перерахунку гешу, не пройде verifyHash(); якщо перерахувати геш, "
        "старий підпис уже не відповідатиме йому, а створити новий без приватного ключа "
        "відправника неможливо. Підписана транзакція з демонстраційного ланцюга у форматі JSON:",
        keep_next=True)
    r.code(demo["6"], size=8)
    r.p("Для перевірки окремих повідомлень реалізовано також клас SignedMessage у форматі "
        "JSON із методичних вказівок (поля publicKey, message, signature, algorithm):",
        keep_next=True)
    r.code(demo["2"], size=8)


def task_block(r: Report, demo: dict):
    r.h2("4. Клас Block та дерево Меркла")
    r.p("Клас Block містить заголовок, транзакції у вигляді дерева Меркла і цифровий підпис "
        "майнера (таблиця 5).")
    rows = [
        ("version", "int", "Версія протоколу (0x20000000)."),
        ("prevHash", "String", "Геш заголовка попереднього блоку (для генезис-блоку — нулі)."),
        ("merkleRoot", "String", "Корінь дерева Меркла транзакцій блоку."),
        ("timestamp", "long", "Мітка часу створення блоку (UNIX, с)."),
        ("difficultyTarget", "long", "Складність у компактному форматі nBits; target = мантиса · 256^(експонента−3)."),
        ("nonce", "long", "32-бітове значення, що перебирається під час майнінгу (початкове значення 0)."),
        ("transactions", "List<Transaction>", "Транзакції блоку; перша — coinbase."),
        ("merkleTree", "MerkleTree", "Геш-дерево транзакцій."),
        ("hash", "String", "Геш заголовка блоку."),
        ("minerPublicKey, signature", "String", "Відкритий ключ майнера та підпис ECDSA над гешем блоку."),
        ("height", "int", "Висота блоку в ланцюгу."),
    ]
    r.table(["Поле", "Тип", "Опис"], rows, [4.2, 3.4, 8.9], "Поля класу Block", font_size=11)
    r.p("Метод **serializeHeader()** записує заголовок у 80-байтний формат Bitcoin: version, "
        "prevHash, merkleRoot, timestamp, difficultyTarget, nonce (числа — little-endian, геші — "
        "у внутрішньому порядку байтів). Метод **calculateHash()** обчислює геш заголовка за "
        "усіма його атрибутами як SHA-256 від SHA-256 заголовка. Метод **mine()** реалізує "
        "Proof-of-Work: перебирає nonce від 0, доки геш не стане меншим або рівним target "
        "(у разі вичерпання 32-бітового nonce збільшується timestamp). Метод **sign()** "
        "підписує геш блоку ключем майнера. Верифікація блоку (**validate()**) перевіряє: "
        "відповідність гешу заголовку, умову PoW, відповідність Merkle root транзакціям, "
        "підпис майнера, наявність coinbase лише на першій позиції та дійсність кожної "
        "транзакції.")
    r.p("Клас MerkleTree будує дерево за правилами Bitcoin: листки — txHash транзакцій, "
        "батьківський вузол — SHA256d конкатенації дочірніх, за непарної кількості вузлів "
        "останній дублюється. Клас зберігає всі рівні дерева, повертає корінь, глибину і "
        "доказ належності (Merkle proof) для будь-якої транзакції. Дерево блоку #2 "
        "демонстраційного ланцюга показано на рисунку 2.")
    r.figure("merkle_tree.png", "Дерево Меркла блоку #2 демонстраційного ланцюга", width_cm=15.5)
    r.p("Сумісність реалізації з Bitcoin перевірено на реальних даних (розділ 11 виводу "
        "програми). Геш заголовка генезис-блоку Bitcoin і блоку №900 000 збігся з даними "
        "експлорерів, а корінь дерева Меркла, побудований з 1 562 txid блоку №900 000, "
        "збігся з полем Merkle root його заголовка; доказ належності для цього блоку "
        "складається з 11 гешів.", keep_next=True)
    r.code(demo["11"], size=8)


def task_blockchain(r: Report, demo: dict, chain: dict):
    r.h2("5. Клас Blockchain")
    r.p("Клас Blockchain зберігає список блоків List<Block> і складність мережі. Конструктор "
        "створює генезис-блок, винагороду за який отримує заданий майнер. Методи класу:")
    for t in ("**mineBlock(transactions, miner)** — додає coinbase-транзакцію (винагорода 50 BTC + "
              "комісії), формує блок із prevHash останнього блоку, виконує майнінг, підписує і додає блок;",
              "**addBlock(block)** — перевіряє зв'язок prevHash, висоту, складність, валідність блоку, "
              "достатність коштів відправників і відсутність повторних транзакцій, після чого додає блок;",
              "**getLatestBlock()**, **getBlock(height)**, **getBlockByHash(hash)**, **size()** — доступ до блоків;",
              "**validateChain() / isChainValid()** — повна перевірка ланцюга від генезис-блоку;",
              "**getBalances() / getBalance(address)** — баланс як похідна величина: сума отриманих "
              "мінус сума витрачених коштів за всіма транзакціями ланцюга (аналог сканування UTXO гаманцем)."):
        r.bullet(t)
    r.figure("chain.png", "Демонстраційний ланцюг із чотирьох блоків", width_cm=16.5)


def task_testing(r: Report, demo: dict, chain: dict):
    r.h2("6. Тестування")
    r.p("Програму перевірено двома способами: демонстраційним сценарієм (клас Main, команда "
        "./run.sh demo) і модульними тестами (./run.sh test). У сценарії створено чотири "
        "гаманці (Alice, Bob, Carol, Miner) і ланцюг зі складністю nBits = 0x1e0fffff "
        "(target = 0x00000fffff00…0, у середньому близько 10⁶ гешів на блок). Результати "
        "майнінгу наведено в таблиці 6.")
    times = {int(m.group(1)): (m.group(2), m.group(3)) for m in re.finditer(
        r"Блок #(\d+) видобуто: nonce = ([\d\s ]+), ([\d,]+) с", demo["4"])}
    rows = []
    for b in chain["blocks"]:
        t = times.get(b["height"], ("", ""))
        rows.append((str(b["height"]), b["hash"][:20] + "…", num(b["nonce"]), str(len(b["transactions"])),
                     t[1].strip()))
    r.table(["Блок", "Геш заголовка", "Nonce", "Транзакцій", "Час, с"], rows,
            [1.4, 7.6, 2.8, 2.4, 2.3], "Результати майнінгу блоків демонстраційного ланцюга",
            font_size=10, mono_cols=(1,))
    r.p("Блок #1 містить транзакцію Miner → Alice 20 BTC і Bob 10 BTC (два виходи) та переказ "
        "Miner → Carol 5 BTC; блок #2 — перекази Alice → Bob 4,5 BTC, Alice → Carol 2 BTC, "
        "Bob → Carol 1,5 BTC; блок #3 — Carol → Alice 0,75 BTC і Bob → Alice 1 BTC та Carol "
        "1 BTC. Результати верифікації кожного блоку і кожної транзакції:", keep_next=True)
    r.code(demo["8"], size=8)
    r.p("Підсумкові баланси, обчислені з транзакцій ланцюга, збігаються з ручним розрахунком "
        "(наприклад, Alice: 20 − 4,5 − 0,00015 − 2 − 0,0001 + 0,75 + 1 = 15,24975 BTC):", keep_next=True)
    r.code(demo["9"], size=9)
    r.p("Для перевірки методів верифікації змодельовано спроби підробки даних. Кожну "
        "з них виявлено або відхилено:", keep_next=True)
    r.code(demo["10"], size=7.5)
    rows = [
        ("а", "Зміна суми в підписаній транзакції", "verifyHash() транзакції; перевірка балансу"),
        ("б", "Зміна суми з перерахунком txHash", "verifySignature(); verifyMerkleRoot() блоку"),
        ("в", "Підміна транзакції в блоці", "verifyMerkleRoot()"),
        ("г", "Підміна з перебудовою дерева і повторним майнінгом", "зв'язок prevHash наступного блоку"),
        ("д", "Витрата коштів понад баланс", "addBlock(): перевірка балансу"),
        ("е", "Повторне включення транзакції", "addBlock(): унікальність txHash"),
        ("є", "Підпис транзакції чужим ключем", "sign(): адреса ключа ≠ адреса відправника"),
    ]
    r.table(["№", "Сценарій", "Чим виявлено"], rows, [1.0, 8.0, 7.5],
            "Сценарії підробки та механізми їх виявлення", font_size=11)

    groups, summary = test_results()
    descr = {
        "CryptoTest": "Тестові вектори SHA-256 і RIPEMD-160, Base58Check, арифметика secp256k1, адреси для відомих ключів",
        "SignatureTest": "Підпис ECDSA у форматі JSON, підробка повідомлення, чужий ключ, пошкоджений підпис",
        "TransactionTest": "Геш і підпис транзакції, кілька виходів, зміна даних, чужий ключ, coinbase",
        "MerkleTreeTest": "Корінь для 1 і непарної кількості листків, реальний блок №900 000, докази Меркла",
        "BlockTest": "Геш реальних заголовків, nBits → target, майнінг, підміна заголовка, транзакцій, підпису",
        "BlockchainTest": "Зв'язок блоків, баланси, перевитрата, повторна транзакція, підробка історії",
        "RawTransactionTest": "Розбір реальної транзакції: txid, структура, P2PKH, типи скриптів",
    }
    rows = [(name, str(len(items)), descr.get(name, "")) for name, items in groups]
    r.p("Модульні тести написано з використанням власного мінімального тестового фреймворку "
        "(анотація @Test і клас TestRunner), оскільки проєкт не має зовнішніх залежностей. "
        "Склад тестів наведено в таблиці 8, повний вивід — у додатку Б.")
    r.table(["Тестовий клас", "Тестів", "Що перевіряється"], rows, [3.9, 1.7, 10.9],
            "Модульні тести", font_size=11)
    r.p(f"Результат запуску: {summary.replace('Пройдено', 'пройдено')}. Усі тести пройдено успішно.")


def conclusions(r: Report):
    r.h1("Висновки")
    r.p("У лабораторній роботі досліджено структуру транзакцій Bitcoin і розроблено програмну "
        "реалізацію примітивів «транзакція», «блок» і «блокчейн» мовою Java.")
    r.p("1. Аналіз реальної транзакції з блоку №900 000 показав модель UTXO в дії: вхід "
        "посилається на вихід попередньої транзакції, розблоковується підписом і відкритим "
        "ключем (P2PKH), а комісія не записується явно і дорівнює різниці сум входів і виходів "
        "(3 440 сатоші). Власний парсер обчислив txid, що збігся з даними експлорера.")
    r.p("2. Клас Transaction забезпечує цілісність і автентичність переказу: геш SHA256d "
        "фіксує всі дані транзакції, а підпис ECDSA на кривій secp256k1 може створити лише "
        "власник приватного ключа адреси відправника. Тести показали, що будь-яка зміна "
        "даних після підпису виявляється.")
    r.p("3. Клас Block реалізує 80-байтний заголовок Bitcoin, дерево Меркла, майнінг "
        "Proof-of-Work і повну верифікацію. Реалізація сумісна з Bitcoin: геші заголовків "
        "генезис-блоку і блоку №900 000 та Merkle root з 1 562 транзакцій збіглися з "
        "реальними значеннями.")
    r.p("4. Клас Blockchain поєднує блоки через prevHash і контролює баланси, тому підміна "
        "будь-якого блоку в історії вимагає повторного майнінгу всіх наступних блоків. Усі "
        "змодельовані атаки (зміна суми, підміна транзакції, перевитрата, повторне "
        "використання, підпис чужим ключем) було виявлено, а 49 модульних тестів пройдено "
        "успішно.")


def sources(r: Report):
    r.h1("Список використаних джерел")
    items = [
        "Nakamoto S. Bitcoin: A Peer-to-Peer Electronic Cash System. 2008. "
        "URL: https://bitcoin.org/bitcoin.pdf (дата звернення: 10.12.2026).",
        "Antonopoulos A. M., Harding D. A. Mastering Bitcoin: Programming the Open Blockchain. "
        "3rd ed. Sebastopol : O'Reilly Media, 2023. 384 p.",
        "Bitcoin Developer Guide: Transactions. URL: https://developer.bitcoin.org/devguide/transactions.html "
        "(дата звернення: 10.12.2026).",
        "Bitcoin Wiki: Protocol documentation. URL: https://en.bitcoin.it/wiki/Protocol_documentation "
        "(дата звернення: 10.12.2026).",
        "Java Cryptography Architecture (JCA) Reference Guide. URL: "
        "https://docs.oracle.com/javase/8/docs/technotes/guides/security/crypto/CryptoSpec.html "
        "(дата звернення: 10.12.2026).",
        "Java Security Standard Algorithm Names. URL: "
        "https://docs.oracle.com/javase/9/docs/specs/security/standard-names.html (дата звернення: 10.12.2026).",
        "SEC 2: Recommended Elliptic Curve Domain Parameters. Version 2.0. Certicom Research, 2010. "
        "URL: https://www.secg.org/sec2-v2.pdf (дата звернення: 10.12.2026).",
        "Dobbertin H., Bosselaers A., Preneel B. RIPEMD-160: A Strengthened Version of RIPEMD. "
        "URL: https://homes.esat.kuleuven.be/~bosselae/ripemd160.html (дата звернення: 10.12.2026).",
        "mempool.space REST API Documentation. URL: https://mempool.space/docs/api/rest "
        "(дата звернення: 10.12.2026).",
        "ДСТУ 3008:2015. Інформація та документація. Звіти у сфері науки і техніки. "
        "Структура та правила оформлення. Київ : ДП «УкрНДНЦ», 2016. 31 с.",
    ]
    for i, t in enumerate(items, 1):
        r.p(f"{i}. {t}")


def appendix_code(r: Report):
    r.h1("Додаток А")
    r.p("Програмний код (фрагменти)", align="center", indent=False, bold=True, space_after=6)
    r.p(f"Повний код програми розміщено в репозиторії {REPO_URL}. Запуск: ./run.sh demo — "
        "демонстрація, ./run.sh test — тести (потрібен JDK 8–15: у JDK 16+ крива secp256k1 "
        "вилучена зі стандартного провайдера SunEC).")
    listings = [
        ("Transaction.java", "public String calculateHash()", "Обчислення гешу транзакції"),
        ("Transaction.java", "public void sign(Wallet sender)", "Підписування транзакції"),
        ("Transaction.java", "public boolean verifySignature()", "Перевірка цифрового підпису транзакції"),
        ("MerkleTree.java", "public MerkleTree(List<String> leafHashes)", "Побудова дерева Меркла"),
        ("Block.java", "public byte[] serializeHeader()", "Серіалізація заголовка блоку"),
        ("Block.java", "public long mine()", "Майнінг блоку (Proof-of-Work)"),
        ("Block.java", "public List<String> validate()", "Верифікація блоку"),
        ("Blockchain.java", "public void addBlock(Block block)", "Додавання блоку до ланцюга"),
        ("Wallet.java", "public static String addressOf(PublicKey publicKey)", "Обчислення біткойн-адреси"),
    ]
    folder = {"Wallet.java": "crypto"}
    for i, (file, sig, title) in enumerate(listings, 1):
        par = r.p(f"Лістинг А.{i} – {title} ({file})", align="left", indent=False, keep_next=True)
        par.paragraph_format.space_before = Pt(10)
        r.code(extract_java(f"{folder.get(file, 'core')}/{file}", sig), size=8.5)


def appendix_tests(r: Report):
    r.h1("Додаток Б")
    r.p("Результати запуску модульних тестів", align="center", indent=False, bold=True, space_after=6)
    r.code((DOCS / "test_output.txt").read_text().strip(), size=8)


def main():
    demo = demo_sections()
    chain = json.loads((DATA / "chain.json").read_text())
    r = Report(FIG, OUT)
    title_page(r, 2, TOPIC, gap_bottom=4)
    goal(r)
    task_analysis(r, demo)
    task_architecture(r)
    task_transaction(r, demo)
    task_block(r, demo)
    task_blockchain(r, demo, chain)
    task_testing(r, demo, chain)
    conclusions(r)
    sources(r)
    appendix_code(r)
    appendix_tests(r)
    r.save()
    print(f"Звіт збережено: {OUT.relative_to(ROOT)}")


if __name__ == "__main__":
    main()
