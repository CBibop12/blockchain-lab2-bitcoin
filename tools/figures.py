"""Схеми для звіту: ланцюг блоків, дерево Меркла, діаграма класів.

Дані беруться з data/chain.json, який створює `./run.sh demo data/chain.json`.
"""

from __future__ import annotations

import json
from pathlib import Path

import matplotlib

matplotlib.use("Agg")
import matplotlib.pyplot as plt
from matplotlib.patches import FancyArrowPatch, FancyBboxPatch

ROOT = Path(__file__).resolve().parent.parent
FIG = ROOT / "figures"

BLUE, BLUE_LIGHT, BLUE_DARK = "#257de0", "#e8f1fc", "#0e3d7e"
GREEN_LIGHT, GREEN = "#e6f4ea", "#008a17"
ORANGE_LIGHT, ORANGE = "#fdeee6", "#f47230"
TEXT, TEXT2 = "#191919", "#666666"
MONO = "DejaVu Sans Mono"

plt.rcParams["font.family"] = "DejaVu Sans"


def short(h: str, n: int = 10) -> str:
    return h[:n] + "…"


def box(ax, x, y, w, h, face, edge, lw=1.4):
    ax.add_patch(FancyBboxPatch((x, y), w, h, boxstyle="round,pad=0,rounding_size=0.12",
                                facecolor=face, edgecolor=edge, linewidth=lw))


def arrow(ax, start, end, color=TEXT2, style="-|>", lw=1.3, rad=0.0):
    ax.add_patch(FancyArrowPatch(start, end, arrowstyle=style, mutation_scale=12, color=color,
                                 linewidth=lw, connectionstyle=f"arc3,rad={rad}"))


def chain_figure(chain: dict):
    blocks = chain["blocks"]
    fig, ax = plt.subplots(figsize=(13, 4.3), dpi=200)
    ax.set_xlim(0, 13)
    ax.set_ylim(0, 4.3)
    ax.axis("off")
    w, h, gap = 2.8, 3.6, 0.42
    for i, b in enumerate(blocks):
        x = 0.15 + i * (w + gap)
        box(ax, x, 0.3, w, h, BLUE_LIGHT, BLUE)
        ax.text(x + w / 2, 0.3 + h - 0.3, f"Блок #{b['height']}", ha="center", va="center",
                fontsize=12, weight="bold", color=BLUE_DARK)
        # заголовок
        box(ax, x + 0.12, 1.55, w - 0.24, 1.75, "white", BLUE, lw=1)
        ax.text(x + 0.22, 3.18, "Заголовок", fontsize=8, color=TEXT2, va="top")
        rows = [("hash", short(b["hash"], 14)), ("prevHash", short(b["prevHash"], 14)),
                ("merkleRoot", short(b["merkleRoot"], 14)), ("bits", b["bits"]),
                ("nonce", f"{b['nonce']:,}".replace(",", " "))]
        for j, (k, v) in enumerate(rows):
            yy = 2.9 - j * 0.27
            ax.text(x + 0.22, yy, k, fontsize=7.5, color=TEXT2, va="center")
            ax.text(x + 1.05, yy, v, fontsize=7.5, color=TEXT, va="center", family=MONO)
        # транзакції
        box(ax, x + 0.12, 0.42, w - 0.24, 1.0, "white", GREEN, lw=1)
        ax.text(x + 0.22, 1.3, f"Транзакції ({len(b['transactions'])})", fontsize=8, color=TEXT2, va="top")
        for j, tx in enumerate(b["transactions"][:3]):
            label = "coinbase" if tx["input"] == "COINBASE" else short(tx["txHash"], 12)
            amount = tx["amount"] / 1e8
            ax.text(x + 0.22, 0.98 - j * 0.2, f"Tx{j}: {label}", fontsize=7, color=TEXT, va="center", family=MONO)
            ax.text(x + w - 0.22, 0.98 - j * 0.2, f"{amount:g} BTC", fontsize=7, color=TEXT2,
                    va="center", ha="right")
        if i > 0:
            prev_x = 0.15 + (i - 1) * (w + gap)
            arrow(ax, (x + 0.12, 2.63), (prev_x + w - 0.12, 2.9), color=ORANGE, lw=1.6)
    ax.text(6.5, 4.12, "prevHash кожного блоку дорівнює гешу заголовка попереднього блоку",
            ha="center", fontsize=9, color=ORANGE)
    fig.tight_layout()
    fig.savefig(FIG / "chain.png")
    plt.close(fig)


def merkle_figure(block: dict):
    levels = block["merkleLevels"]  # [листки, …, корінь]
    txs = block["transactions"]
    fig, ax = plt.subplots(figsize=(10, 4.4), dpi=200)
    ax.set_xlim(0, 10)
    ax.set_ylim(0, 4.6)
    ax.axis("off")
    n_leaves = len(levels[0])
    slot = 10 / n_leaves
    positions = []
    for d, level in enumerate(levels):
        y = 1.15 + d * 1.15
        width_per = 10 / len(level)
        pos = []
        for k, hsh in enumerate(level):
            cx = width_per * (k + 0.5)
            pos.append((cx, y))
            w = 1.9
            face, edge = (ORANGE_LIGHT, ORANGE) if d == len(levels) - 1 else (BLUE_LIGHT, BLUE)
            box(ax, cx - w / 2, y - 0.25, w, 0.5, face, edge)
            name = ("Merkle root" if d == len(levels) - 1
                    else f"Hash{k}" if d == 0 else "Hash" + "".join(str(i) for i in range(2 * k, 2 * k + 2)))
            ax.text(cx, y + 0.08, name, ha="center", va="center", fontsize=8, color=TEXT2)
            ax.text(cx, y - 0.11, short(hsh, 12), ha="center", va="center", fontsize=8, family=MONO, color=TEXT)
        positions.append(pos)
    for d in range(1, len(levels)):
        for k, (cx, cy) in enumerate(positions[d]):
            for child in (2 * k, 2 * k + 1):
                if child < len(positions[d - 1]):
                    px, py = positions[d - 1][child]
                    arrow(ax, (px, py + 0.25), (cx, cy - 0.25), color=TEXT2, lw=1)
    for k in range(n_leaves):
        cx = slot * (k + 0.5)
        box(ax, cx - 0.8, 0.12, 1.6, 0.42, GREEN_LIGHT, GREEN)
        tx = txs[k]
        label = "Tx0 (coinbase)" if tx["input"] == "COINBASE" else f"Tx{k}: {tx['amount'] / 1e8:g} BTC"
        ax.text(cx, 0.33, label, ha="center", va="center", fontsize=8, color=TEXT)
        arrow(ax, (cx, 0.54), (cx, 0.9), color=GREEN, lw=1)
    ax.text(0.05, 4.45, f"Блок #{block['height']}: батьківський вузол = SHA256d(лівий ‖ правий)",
            fontsize=9, color=TEXT2)
    fig.tight_layout()
    fig.savefig(FIG / "merkle_tree.png")
    plt.close(fig)


def class_box(ax, x, y, w, title, fields, methods, face=BLUE_LIGHT, edge=BLUE):
    line = 0.215
    h = 0.42 + line * (len(fields) + len(methods)) + 0.18
    box(ax, x, y - h, w, h, face, edge)
    ax.text(x + w / 2, y - 0.22, title, ha="center", va="center", fontsize=9.5, weight="bold", color=BLUE_DARK)
    ax.plot([x, x + w], [y - 0.42, y - 0.42], color=edge, linewidth=0.8)
    yy = y - 0.42 - line / 2 - 0.04
    for f in fields:
        ax.text(x + 0.1, yy, f, fontsize=6.8, family=MONO, va="center", color=TEXT)
        yy -= line
    ax.plot([x, x + w], [yy + line / 2, yy + line / 2], color=edge, linewidth=0.8)
    yy -= 0.08
    for m in methods:
        ax.text(x + 0.1, yy, m, fontsize=6.8, family=MONO, va="center", color=TEXT)
        yy -= line
    return (x, y, w, h)


def classes_figure():
    fig, ax = plt.subplots(figsize=(13, 8.2), dpi=200)
    ax.set_xlim(0, 13)
    ax.set_ylim(0, 8.2)
    ax.axis("off")
    bc = class_box(ax, 0.2, 8.0, 3.6, "Blockchain",
                   ["- blocks: List<Block>", "- difficultyTarget: long"],
                   ["+ mineBlock(txs, miner): Block", "+ addBlock(block)", "+ getLatestBlock(): Block",
                    "+ getBlock(height): Block", "+ validateChain(): List<String>", "+ getBalance(address): long"])
    blk = class_box(ax, 4.6, 8.0, 3.9, "Block",
                    ["- version: int", "- prevHash: String", "- merkleRoot: String", "- timestamp: long",
                     "- difficultyTarget: long (nBits)", "- nonce: long", "- transactions: List<Transaction>",
                     "- merkleTree: MerkleTree", "- hash, signature: String"],
                    ["+ serializeHeader(): byte[80]", "+ calculateHash(): String", "+ mine(): long",
                     "+ sign(miner: Wallet)", "+ verifyHash/ProofOfWork()", "+ verifyMerkleRoot/Signature()",
                     "+ validate(): List<String>"])
    mt = class_box(ax, 9.3, 8.0, 3.5, "MerkleTree",
                   ["- levels: List<List<byte[]>>"],
                   ["+ getRoot(): String", "+ getDepth(): int", "+ getProof(i): List<ProofStep>",
                    "+ verifyProof(leaf, proof, root)"])
    tx = class_box(ax, 4.6, 3.75, 3.9, "Transaction",
                   ["- inputAddress: String", "- outputs: List<TxOutput>", "- amount, fee: long",
                    "- txTimestamp: long", "- txHash: String", "- senderPublicKey, signature"],
                   ["+ calculateHash(): String", "+ sign(sender: Wallet)", "+ verifyHash(): boolean",
                    "+ verifySignature(): boolean", "+ toJson(): String"],
                   face=GREEN_LIGHT, edge=GREEN)
    out = class_box(ax, 9.3, 3.75, 3.5, "TxOutput",
                    ["- address: String", "- amount: long"], [], face=GREEN_LIGHT, edge=GREEN)
    w = class_box(ax, 0.2, 3.75, 3.6, "Wallet",
                  ["- privateKey: PrivateKey", "- publicKey: PublicKey", "- address: String"],
                  ["+ generate(name): Wallet", "+ fromPrivateKey(name, hex)", "+ sign(data): byte[]",
                   "+ verify(key, data, sig)", "+ addressOf(key): String"],
                  face=ORANGE_LIGHT, edge=ORANGE)
    sm = class_box(ax, 9.3, 2.3, 3.5, "SignedMessage",
                   ["- publicKey, message", "- signature, algorithm"],
                   ["+ sign(wallet, text)", "+ verify(): boolean", "+ toJson() / fromJson()"],
                   face=ORANGE_LIGHT, edge=ORANGE)

    def mid_bottom(b):
        return (b[0] + b[2] / 2, b[1] - b[3])

    # композиції / залежності
    arrow(ax, (bc[0] + bc[2], 7.2), (blk[0], 7.2), color=BLUE_DARK, style="-|>")
    ax.text((bc[0] + bc[2] + blk[0]) / 2, 7.3, "1..*", ha="center", fontsize=7.5, color=TEXT2)
    arrow(ax, (blk[0] + blk[2], 7.2), (mt[0], 7.2), color=BLUE_DARK)
    ax.text((blk[0] + blk[2] + mt[0]) / 2, 7.3, "1", ha="center", fontsize=7.5, color=TEXT2)
    arrow(ax, mid_bottom(blk), (tx[0] + tx[2] / 2, tx[1]), color=BLUE_DARK)
    ax.text(mid_bottom(blk)[0] + 0.1, (mid_bottom(blk)[1] + tx[1]) / 2, "1..*", fontsize=7.5, color=TEXT2)
    arrow(ax, (tx[0] + tx[2], 3.2), (out[0], 3.2), color=GREEN)
    ax.text((tx[0] + tx[2] + out[0]) / 2, 3.3, "1..*", ha="center", fontsize=7.5, color=TEXT2)
    arrow(ax, (tx[0], 2.4), (w[0] + w[2], 2.4), color=ORANGE, style="-|>")
    ax.text((tx[0] + w[0] + w[2]) / 2, 2.27, "підпис /\nперевірка", ha="center", va="top",
            fontsize=7, color=TEXT2)
    # SignedMessage → Wallet: обхід під класом Transaction
    sm_y = sm[1] - sm[3] / 2
    gap_x = (tx[0] + tx[2] + sm[0]) / 2
    low_y = tx[1] - tx[3] - 0.25
    wallet_x = w[0] + w[2] / 2
    ax.plot([sm[0], gap_x, gap_x, wallet_x], [sm_y, sm_y, low_y, low_y], color=ORANGE, linewidth=1.3)
    arrow(ax, (wallet_x, low_y), (wallet_x, w[1] - w[3]), color=ORANGE)
    ax.text(wallet_x + 0.1, low_y + 0.08, "SignedMessage використовує Wallet", fontsize=7, color=TEXT2)
    ax.text(0.2, 0.12, "Синім — блоки та ланцюг, зеленим — транзакції, оранжевим — криптографічні примітиви "
            "(пакет lab2.crypto: Hashing, Ripemd160, Base58, Secp256k1)", fontsize=8, color=TEXT2)
    fig.tight_layout()
    fig.savefig(FIG / "classes.png")
    plt.close(fig)


def main():
    FIG.mkdir(exist_ok=True)
    chain = json.loads((ROOT / "data" / "chain.json").read_text())
    chain_figure(chain)
    merkle_figure(chain["blocks"][2])
    classes_figure()
    print("Схеми збережено в figures/")


if __name__ == "__main__":
    main()
