"""Спільні засоби генерації звітів DOCX за вимогами ДСТУ 3008:2015.

А4; поля: ліве 30 мм, праве 15 мм, верхнє та нижнє 20 мм; Times New Roman 14 пт;
інтервал 1,5; абзацний відступ 1,25 см; нумерація сторінок угорі праворуч
(титульна сторінка не нумерується); підписи рисунків — під рисунком,
назви таблиць — над таблицею.
"""

from __future__ import annotations

from pathlib import Path

from docx import Document
from docx.enum.table import WD_TABLE_ALIGNMENT
from docx.enum.text import WD_ALIGN_PARAGRAPH, WD_BREAK, WD_COLOR_INDEX
from docx.oxml import OxmlElement
from docx.oxml.ns import qn
from docx.shared import Cm, Mm, Pt


FONT = "Times New Roman"
MONO = "Courier New"

# --------------------------------------------------------------------------
# Допоміжні функції форматування
# --------------------------------------------------------------------------

class Report:
    def __init__(self, fig_dir: Path, out_path: Path):
        self.fig_dir = fig_dir
        self.out_path = out_path
        self.doc = Document()
        self.fig_n = 0
        self.tab_n = 0
        self._setup()

    def _setup(self):
        sec = self.doc.sections[0]
        sec.page_height, sec.page_width = Mm(297), Mm(210)
        sec.left_margin, sec.right_margin = Mm(30), Mm(15)
        sec.top_margin, sec.bottom_margin = Mm(20), Mm(20)
        sec.header_distance = Mm(10)
        sec.different_first_page_header_footer = True

        normal = self.doc.styles["Normal"]
        normal.font.name = FONT
        normal.font.size = Pt(14)
        normal.element.rPr.rFonts.set(qn("w:eastAsia"), FONT)
        pf = normal.paragraph_format
        pf.line_spacing = 1.5
        pf.space_before = pf.space_after = Pt(0)

        # номер сторінки у верхньому правому куті
        p = sec.header.paragraphs[0]
        p.alignment = WD_ALIGN_PARAGRAPH.RIGHT
        self._field(p, "PAGE")

    @staticmethod
    def _field(paragraph, code):
        run = paragraph.add_run()
        for tag, text in (("begin", None), (None, code), ("separate", None), ("end", None)):
            if tag:
                el = OxmlElement("w:fldChar")
                el.set(qn("w:fldCharType"), tag)
            else:
                el = OxmlElement("w:instrText")
                el.set(qn("xml:space"), "preserve")
                el.text = text
            run._r.append(el)
            if tag == "separate":
                t = OxmlElement("w:t")
                t.text = "1"
                run._r.append(t)

    def p(self, text="", *, align="justify", indent=True, bold=False, italic=False,
          size=None, space_after=0, keep_next=False, highlight=False):
        """Абзац. Фрагменти між ** ** — напівжирні, між [[ ]] — підсвічені поля для заповнення."""
        par = self.doc.add_paragraph()
        par.alignment = {
            "justify": WD_ALIGN_PARAGRAPH.JUSTIFY, "center": WD_ALIGN_PARAGRAPH.CENTER,
            "left": WD_ALIGN_PARAGRAPH.LEFT, "right": WD_ALIGN_PARAGRAPH.RIGHT,
        }[align]
        pf = par.paragraph_format
        pf.first_line_indent = Cm(1.25) if indent else Cm(0)
        pf.space_after = Pt(space_after)
        pf.keep_with_next = keep_next
        self._runs(par, text, bold=bold, italic=italic, size=size, highlight=highlight)
        return par

    @staticmethod
    def _runs(par, text, *, bold=False, italic=False, size=None, highlight=False, font=None):
        import re
        for part in re.split(r"(\*\*.+?\*\*|\[\[.+?\]\])", text):
            if not part:
                continue
            b, hl = bold, highlight
            if part.startswith("**"):
                part, b = part[2:-2], True
            elif part.startswith("[["):
                part, hl = "[" + part[2:-2] + "]", True
            r = par.add_run(part)
            r.bold, r.italic = b, italic
            if size:
                r.font.size = Pt(size)
            if font:
                r.font.name = font
                r._element.rPr.rFonts.set(qn("w:eastAsia"), font)
            if hl:
                r.font.highlight_color = WD_COLOR_INDEX.YELLOW

    def bullet(self, text):
        par = self.p("– " + text, indent=True)
        return par

    def h1(self, text, new_page=True):
        par = self.p(text.upper(), align="center", indent=False, bold=True,
                     space_after=12, keep_next=True)
        par.paragraph_format.page_break_before = new_page
        return par

    def h2(self, text):
        par = self.p(text, align="justify", indent=True, bold=True, keep_next=True)
        par.paragraph_format.space_before = Pt(12)
        par.paragraph_format.space_after = Pt(6)
        return par

    def page_break(self):
        self.doc.add_paragraph().add_run().add_break(WD_BREAK.PAGE)

    def figure(self, name, caption, width_cm=16.0):
        self.fig_n += 1
        par = self.doc.add_paragraph()
        par.alignment = WD_ALIGN_PARAGRAPH.CENTER
        par.paragraph_format.first_line_indent = Cm(0)
        par.paragraph_format.space_before = Pt(6)
        par.paragraph_format.keep_with_next = True
        par.add_run().add_picture(str(self.fig_dir / name), width=Cm(width_cm))
        self.p(f"Рисунок {self.fig_n} – {caption}", align="center", indent=False,
               space_after=6)
        return self.fig_n

    def table(self, header, rows, widths_cm, caption, font_size=11, mono_cols=()):
        self.tab_n += 1
        cap = self.p(f"Таблиця {self.tab_n} – {caption}", align="left", indent=False,
                     keep_next=True)
        cap.paragraph_format.space_before = Pt(6)
        t = self.doc.add_table(rows=1, cols=len(header))
        t.style = "Table Grid"
        t.alignment = WD_TABLE_ALIGNMENT.CENTER
        for i, h in enumerate(header):
            self._cell(t.rows[0].cells[i], h, font_size, bold=True, center=True)
        for row in rows:
            cells = t.add_row().cells
            for i, v in enumerate(row):
                self._cell(cells[i], str(v), font_size,
                           font=MONO if i in mono_cols else None)
        t.autofit = False
        for row in t.rows:
            for i, w in enumerate(widths_cm):
                row.cells[i].width = Cm(w)
        # ширини також у сітці таблиці (tblGrid) — їх використовують Word і Pages
        for col, w in zip(t._tbl.tblGrid.findall(qn("w:gridCol")), widths_cm):
            col.set(qn("w:w"), str(int(Cm(w).twips)))
        tblPr = t._tbl.tblPr
        layout = OxmlElement("w:tblLayout")
        layout.set(qn("w:type"), "fixed")
        tblPr.append(layout)
        # повтор шапки таблиці на новій сторінці
        trPr = t.rows[0]._tr.get_or_add_trPr()
        el = OxmlElement("w:tblHeader")
        el.set(qn("w:val"), "true")
        trPr.append(el)
        self.doc.add_paragraph().paragraph_format.line_spacing = 1.0
        return self.tab_n

    def _cell(self, cell, text, size, bold=False, center=False, font=None):
        cell.paragraphs[0].text = ""
        par = cell.paragraphs[0]
        par.alignment = WD_ALIGN_PARAGRAPH.CENTER if center else WD_ALIGN_PARAGRAPH.LEFT
        par.paragraph_format.first_line_indent = Cm(0)
        par.paragraph_format.line_spacing = 1.0
        self._runs(par, text, bold=bold, size=size, font=font)

    def code(self, text, size=10):
        for line in text.strip("\n").split("\n"):
            par = self.doc.add_paragraph()
            par.paragraph_format.first_line_indent = Cm(0)
            par.paragraph_format.line_spacing = 1.0
            r = par.add_run(line if line else " ")
            r.font.name = MONO
            r._element.rPr.rFonts.set(qn("w:eastAsia"), MONO)
            r.font.size = Pt(size)

    def save(self):
        self.out_path.parent.mkdir(exist_ok=True)
        self.doc.save(self.out_path)



UNIVERSITY = "Харківський національний університет імені В.Н. Каразіна"
DEPARTMENT = "Кафедра математичного моделювання та аналізу даних"
STUDENT = ("Виконав:", "студент групи ЗКС-31", "Рекачинський Олександр Станіславович")
TEACHER = ("Перевірила:", "Доцент", "Родінко Марія Юріївна")
CITY = "Харків"


def title_page(r: Report, lab_no: int, topic: str, year: int = 2026, gap_bottom: int = 6):
    r.p("МІНІСТЕРСТВО ОСВІТИ І НАУКИ УКРАЇНИ", align="center", indent=False, bold=True)
    r.p(UNIVERSITY, align="center", indent=False, bold=True)
    r.p(DEPARTMENT, align="center", indent=False, bold=True)
    for _ in range(4):
        r.p(indent=False)
    r.p("ЗВІТ", align="center", indent=False, bold=True, size=16)
    r.p(f"з лабораторної роботи №{lab_no}", align="center", indent=False)
    r.p("з дисципліни «Технології блокчейн та криптовалютні операційні платформи»",
        align="center", indent=False)
    r.p(f"на тему: «{topic}»",
        align="center", indent=False)
    for _ in range(3):
        r.p(indent=False)
    for line in (*STUDENT, "", *TEACHER):
        par = r.p(line, align="left", indent=False)
        par.paragraph_format.left_indent = Cm(9)
    for _ in range(gap_bottom):
        r.p(indent=False)
    r.p(f"{CITY} – {year}", align="center", indent=False)


