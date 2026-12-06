#!/usr/bin/env python3
"""Erzeugt das Zifferblatt der Calendar Ring Clock im Watch Face Format (Phase 5, #93).

Schreibt src/main/res/raw/watchface.xml aus den Maßen des Kerns (clockface: ClockLayout.kt,
ClockFace.kt), damit Zifferblatt und App gleich aussehen. Seit 29.11.2026 ohne Marke (User,
Variante A2): Uhrzeit über dem Mittelpunkt, der Kasten des Schritts gespiegelt darunter; bis dahin
Bildzeichen (lcars_mark.png) und Schriftzug oben, Uhrzeit unter dem Mittelpunkt. Ändert sich im
Kern etwas, hier nachziehen und neu erzeugen:

    python3 -I watchface/tools/watchface.py      (aus dem App-Repo, braucht Pillow)

Einheiten wie im Kern: Mitte 0/0, Außenkreis R = 190, halbe Breite HALF = 235; das Zifferblatt
ist 2 * HALF = 470 Einheiten groß, WFF rechnet es auf die Pixel der Uhr um.
"""

from pathlib import Path
from xml.sax.saxutils import escape

from PIL import ImageFont

ROOT = Path(__file__).resolve().parents[1]
FONT = ROOT / "src/main/res/font/antonio.ttf"
OUT_XML = ROOT / "src/main/res/raw/watchface.xml"

WFF_VERSION = 4  # nur fürs Lesen; gilt aus dem Manifest

# Kern (ClockGeometry, ClockFace)
R = 190.0
HALF = 235.0
SIZE = int(2 * HALF)
C = HALF  # Mitte in Koordinaten des Zifferblatts
LANE_STEP = 14.0
WIDTH = 6.0
ARC_THICKNESS = WIDTH
BOUND_PAD = 6.0
# Rand des Platzes je Seite um die Bahn: Die Uhr schneidet den Bogen am BoundingArc ab, und der
# reicht von seiner Kreislinie nur nach innen (thickness). Mit dem Rand auf der Bahn blieb nur die
# innere Hälfte des Strichs (3 statt 6 px, gemessen 27.11.2026); darum liegt er BOUND_PAD außen.
LANES = 3  # Plätze für Bahnen (Lanes.COUNT in der App; WFF erlaubt höchstens 8 Plätze)
# Ansicht 12 h wie die Startansicht der App (ClockView.HALF, seit 28.11.2026; vorher 24 h): ein
# Umlauf ist die laufende Hälfte des Tages, 0–12 oder 12–24 Uhr, 12 Striche, lang alle 3 h.
HOURS = 12
TICKS, MAJOR = 12, 3
# Ziffern oben, rechts, unten, links wie Clock.layout (ClockLayout.kt): vormittags 12, 3, 6, 9,
# nachmittags 24, 15, 18, 21; der obere Strich trägt das Ende des Umlaufs.
NUMERALS = [((0, -1), "12", "24"), ((1, 0), "3", "15"), ((0, 1), "6", "18"), ((-1, 0), "9", "21")]
# Stunden mit Minutenanteil in der laufenden Hälfte (WFF 1): Zeiger und Gedimmtes.
HOUR_IN_TURN = "[HOUR_0_11_MINUTE]"
DEG_PER_HOUR = 360 / HOURS
FONT_SCALE = 1.4  # Schrift der Uhr am Handgelenk (FONT_SCALE in app/…/MainActivity.kt)
FRAME_PAD_X, FRAME_PAD_Y, FRAME_RADIUS = 12.0, 3.0, 8.0
# Mitte des Datums rechts auf halbem Weg vom Mittelpunkt zum Kreis (DATE_X in ClockFace.kt, seit
# 29.11.2026; vorher rechter Rand dicht am Kreis, R − WIDTH / 2 − 6).
DATE_X = R / 2
TIME_BASELINE = -34.0  # Grundlinie der Uhrzeit über dem Mittelpunkt, × FONT_SCALE (ClockFace ohne Marke)
STEP_BOX = 180.0  # feste Breite der Zeilen des Schritts (WFF misst keinen Text)
APP = "org.lcarsng.clock/org.lcarsng.clock.presentation.MainActivity"  # Tippen auf die Mitte
TAP_RADIUS = 70.0  # unsichtbare Fläche um den Mittelpunkt, die die App öffnet
LAUNCH = f'<Launch target="{APP}"/>'
# Wochentag wie in der App: groß (<Upper>) und ohne Punkt am Ende („Fr.“ → „FR“, Clock.centre).
_W = "[DAY_OF_WEEK_S]"
WEEKDAY = (f"subText({_W}, textLength({_W}) - 1, textLength({_W})) == &quot;.&quot; "
           f"? subText({_W}, 0, textLength({_W}) - 1) : {_W}")
# Chinesisch und Japanisch mit dem Tag zuerst wie in der App (Clock.day, Wahl des Users 29.11.2026):
# WFF kennt die Sprache nicht, sie folgt aus dem Wochentag des Systems (zh-Hans 周一 … 周日,
# zh-Hant 週一 … 週日, ja 月 … 日). Antonio hat keine CJK-Zeichen, die Uhr setzt sie in der
# Systemschrift, ein Zeichen etwa 1 em breit (CJK_EM).
ZH_DAYS = [p + d for p in ("周", "週") for d in "一二三四五六日"]
JA_DAYS = list("月火水木金土日")
CJK_EM = 1.0
DATE_LANGS = (
    ("zh", " || ".join(f'{_W} == "{d}"' for d in ZH_DAYS), "%s日 %s", "28 ", 3),
    ("ja", " || ".join(f'{_W} == "{d}"' for d in JA_DAYS), "%s日(%s)", "28()", 2),
)

# Antonio: Ober- und Unterlänge je em (gemessen mit Pillow, getmetrics bei 1000)
ASCENT, DESCENT = 1.155, 0.140
LINE = ASCENT + DESCENT

# Farben (ClockPalette; Ruhemodus wie app/…/MainActivity.kt). Seit 03.12.2026 (Wahl des Users,
# Variante D der Matrix docs/theme/2026-12-03_uhr-dynamische-farben.png im privaten Repo) schwarz
# statt der Kartenfläche (#07253F); die Farbe des Rahmens wählt der Nutzer im Editor des
# Zifferblatts (ACCENTS), denn WFF kennt das Farbthema der Uhr nicht (keine Datenquelle dafür).
CARD = "#FF000000"
PAST = "#99000000"  # Grund mit 0,6 über dem Vergangenen (1 − pastOpacity 0,4)
TEXT = "#FFFEFEFE"
HAND = "#FFFF3B4F"
DATE_BOX = "#B3000000"  # Grund mit 0,7 (DATE_OPACITY)

# Farben des Rahmens zur Wahl im Editor (ColorConfiguration „accent“): Name der Zeichenkette und
# Farbe. Hellblau wie bisher zuerst (Vorgabe); Beige wie system_accent1_200 der Pixel Watch 5 im
# Preset #CFC6B4 (gemessen 03.12.2026). Je Option vier Töne: Rahmen, Linien 0,18, lange Striche
# 0,9, kurze Striche 0,4 (FRAME, FRAME_LINE, TICK_MAJOR, TICK_MINOR).
ACCENTS = [
    ("color_blue", "A7D4FF"),
    ("color_beige", "C2B79D"),
    ("color_green", "A8D5A2"),
    ("color_peach", "FFB59A"),
    ("color_pink", "F2B8C6"),
    ("color_lavender", "C9BEFF"),
    ("color_grey", "D3D3D6"),
]
FRAME, FRAME_LINE, TICK_MAJOR, TICK_MINOR = (f"[CONFIGURATION.accent.{n}]" for n in range(4))


def accent_config():
    options = "\n".join(
        f'      <ColorOption id="{n}" displayName="@string/{name}" colors="#FF{rgb} #2E{rgb} #E6{rgb} #66{rgb}"/>'
        for n, (name, rgb) in enumerate(ACCENTS))
    return (f'  <UserConfigurations>\n    <ColorConfiguration id="accent" displayName="@string/color_label" defaultValue="0">\n'
            f"{options}\n    </ColorConfiguration>\n  </UserConfigurations>")

# Ruhemodus: Deckkraft 0–255 (frame 0,6, text 0,7, hand 0,8, Bögen 0,55)
A_FRAME, A_TEXT, A_HAND, A_MARKS = 153, 178, 204, 140


_font_cache = {}


def font(size_px):
    if size_px not in _font_cache:
        _font_cache[size_px] = ImageFont.truetype(str(FONT), size_px)
    return _font_cache[size_px]


def text_width(text, size):
    """Breite eines Texts in Einheiten bei Schriftgröße size (Einheiten)."""
    f = font(1000)
    return f.getlength(text) * size / 1000


def f(v):
    return f"{v:.2f}".rstrip("0").rstrip(".")


def i(v):
    """Lage und Größe eines Teils (PartText, PartImage, …): WFF liest sie nur ganzzahlig."""
    return str(round(v))


def part_text(name, x, y, w, h, text, size, color, align="CENTER", ambient_alpha=None, launch=False, spacing=None):
    v = f'\n      <Variant mode="AMBIENT" target="alpha" value="{ambient_alpha}"/>' if ambient_alpha is not None else ""
    if launch:
        v += f"\n      {LAUNCH}"
    sp = f' letterSpacing="{f(spacing)}"' if spacing is not None else ""
    return f"""    <PartText x="{i(x)}" y="{i(y)}" width="{i(w)}" height="{i(h)}" name="{name}">{v}
      <Text align="{align}">
        <Font family="antonio" size="{f(size)}"{sp} color="{color}">{text}</Font>
      </Text>
    </PartText>"""


def build():
    out = []
    add = out.append

    # Grund: schwarz (seit 03.12.2026, vorher die Kartenfläche), im Ruhemodus der Grund der Szene.
    add(f"""    <PartDraw x="0" y="0" width="{SIZE}" height="{SIZE}" name="Background">
      <Variant mode="AMBIENT" target="alpha" value="0"/>
      <Rectangle x="0" y="0" width="{SIZE}" height="{SIZE}"><Fill color="{CARD}"/></Rectangle>
    </PartDraw>""")

    # Zifferblatt: Kreis und Striche (12 h, alle 3 h lang), drawFace in ClockFace.kt.
    lines = []  # der Kreis R kommt nach dem Dimmen (unten), damit er nicht mitgedimmt wird
    import math
    for n in range(TICKS):
        major = n % MAJOR == 0
        a = n / TICKS * 2 * math.pi
        r0, r1 = R + 5, R + (15 if major else 10)
        sx, sy = C + r0 * math.sin(a), C - r0 * math.cos(a)
        ex, ey = C + r1 * math.sin(a), C - r1 * math.cos(a)
        color = TICK_MAJOR if major else TICK_MINOR
        lines.append(f"""      <Line startX="{f(sx)}" startY="{f(sy)}" endX="{f(ex)}" endY="{f(ey)}"><Stroke color="{color}" thickness="{2.5 if major else 1.2}" cap="ROUND"/></Line>""")
    add(f"""    <PartDraw x="0" y="0" width="{SIZE}" height="{SIZE}" name="Dial">
      <Variant mode="AMBIENT" target="alpha" value="{A_FRAME}"/>
{chr(10).join(lines)}
    </PartDraw>""")

    # Ziffern auf R + 30 (Mitte des Kastens auf dem Punkt), je nach Hälfte des Tages.
    ns = 20 * FONT_SCALE
    for (dx, dy), am, pm in NUMERALS:
        cx, cy = C + dx * (R + 30), C + dy * (R + 30)
        label = f'<Template>%s<Parameter expression="[HOUR_0_23] &lt; 12 ? &quot;{am}&quot; : &quot;{pm}&quot;"/></Template>'
        add(part_text(f"Numeral{am}", cx - 30, cy - LINE * ns / 2, 60, LINE * ns, label, ns, FRAME, ambient_alpha=A_FRAME))

    # Bahnen: je eine Komplikation WEIGHTED_ELEMENTS aus der App (Lane 1–3), Bogen über die
    # laufenden 12 h (die App liefert 0–12 bzw. 12–24 Uhr und wechselt zur vollen Hälfte selbst).
    # Bogen und Rand des Platzes enden bei 359,9°: 360° liest die Laufzeit als 0° (Bogen ohne
    # Länge, nur die runden Kappen; Emulator Wear OS 7, Renderer 4.0.07, 27.11.2026).
    for lane in range(LANES):
        r = R - lane * LANE_STEP
        add(f"""    <ComplicationSlot x="0" y="0" width="{SIZE}" height="{SIZE}" slotId="{lane + 1}" name="Lane{lane + 1}" displayName="@string/slot_lane{lane + 1}" supportedTypes="WEIGHTED_ELEMENTS EMPTY" isCustomizable="TRUE">
      <BoundingArc centerX="{f(C)}" centerY="{f(C)}" width="{f(2 * (r + BOUND_PAD))}" height="{f(2 * (r + BOUND_PAD))}" thickness="{f(2 * BOUND_PAD)}" startAngle="0" endAngle="359.9"/>
      <DefaultProviderPolicy defaultSystemProvider="EMPTY" defaultSystemProviderType="EMPTY" primaryProvider="org.lcarsng.clock/org.lcarsng.clock.complication.Lane{lane + 1}ComplicationService" primaryProviderType="WEIGHTED_ELEMENTS"/>
      <Complication type="WEIGHTED_ELEMENTS">
        <PartDraw x="0" y="0" width="{SIZE}" height="{SIZE}" name="Lane{lane + 1}Arc">
          <Variant mode="AMBIENT" target="alpha" value="{A_MARKS}"/>
          <Arc centerX="{f(C)}" centerY="{f(C)}" width="{f(2 * r)}" height="{f(2 * r)}" startAngle="0" endAngle="359.9">
            <WeightedStroke colors="[COMPLICATION.WEIGHTED_ELEMENTS_COLORS]" weights="[COMPLICATION.WEIGHTED_ELEMENTS_WEIGHTS]" thickness="{f(ARC_THICKNESS)}" discreteGap="0" interpolate="false" cap="ROUND"/>
          </Arc>
        </PartDraw>
      </Complication>
      <Complication type="EMPTY"/>
    </ComplicationSlot>""")

    # Vergangenes gedimmt wie in der App (dimPast, pastOpacity 0,4), nur wach: ein Ring im
    # Grund mit 60 % Deckkraft über allen Bahnen, vom Beginn der Hälfte (0 bzw. 12 Uhr) bis
    # jetzt. Auf der einfarbigen Fläche ergibt das genau die 40 % der App (0,6 · Grund + 0,4 ·
    # Bogen über Grund).
    inner = R - (LANES - 1) * LANE_STEP - WIDTH / 2 - 1
    outer = R + WIDTH / 2 + 1
    mid, band = (inner + outer) / 2, outer - inner
    add(f"""    <PartDraw x="0" y="0" width="{SIZE}" height="{SIZE}" name="Past">
      <Variant mode="AMBIENT" target="alpha" value="0"/>
      <Arc centerX="{f(C)}" centerY="{f(C)}" width="{f(2 * mid)}" height="{f(2 * mid)}" startAngle="0" endAngle="0">
        <Transform target="endAngle" value="{HOUR_IN_TURN} * {f(DEG_PER_HOUR)}"/>
        <Stroke color="{PAST}" thickness="{f(band)}" cap="BUTT"/>
      </Arc>
    </PartDraw>""")

    # Kreis R über dem Gedimmten (in der App gehört er zum Zifferblatt, nicht zu den Bögen).
    add(f"""    <PartDraw x="0" y="0" width="{SIZE}" height="{SIZE}" name="Circle">
      <Variant mode="AMBIENT" target="alpha" value="{A_FRAME}"/>
      <Ellipse x="{f(C - R)}" y="{f(C - R)}" width="{f(2 * R)}" height="{f(2 * R)}"><Stroke color="{FRAME_LINE}" thickness="1"/></Ellipse>
    </PartDraw>""")

    # Datum rechts wie ein Datumsfenster, mittig auf R / 2: Kasten zu 70 % deckend über den Bögen,
    # so breit wie der breiteste Text (WFF misst keinen Text).
    # Je Sprache eine eigene Breite und Vorlage, umgeschaltet mit <Condition> (date_condition).
    ds = 18 * FONT_SCALE
    dh = LINE * ds
    date_widths = {"": text_width("WED 28", ds)}
    for key, _, _, latin, cjk in DATE_LANGS:
        date_widths[key] = text_width(latin, ds) + cjk * CJK_EM * ds

    def date_box(key):
        dw = date_widths[key]
        return (DATE_X - dw / 2 - FRAME_PAD_X, -dh / 2 - FRAME_PAD_Y, DATE_X + dw / 2 + FRAME_PAD_X, dh / 2 + FRAME_PAD_Y)

    def rect(box, paint):
        return (f'<RoundRectangle x="{f(C + box[0])}" y="{f(C + box[1])}" width="{f(box[2] - box[0])}" '
                f'height="{f(box[3] - box[1])}" cornerRadiusX="{f(FRAME_RADIUS)}" cornerRadiusY="{f(FRAME_RADIUS)}">{paint}</RoundRectangle>')

    def date_condition(part):
        """part(key) je Sprache, in einer <Condition> nach dem Wochentag; sonst die Vorgabe."""
        exprs = "\n".join(f'        <Expression name="{k}"><![CDATA[{e}]]></Expression>' for k, e, *_ in DATE_LANGS)
        cases = "\n".join(f'      <Compare expression="{k}">\n{part(k)}\n      </Compare>' for k, *_ in DATE_LANGS)
        return (f"    <Condition>\n      <Expressions>\n{exprs}\n      </Expressions>\n{cases}\n"
                f"      <Default>\n{part('')}\n      </Default>\n    </Condition>")

    add(date_condition(lambda k: f"""    <PartDraw x="0" y="0" width="{SIZE}" height="{SIZE}" name="DateBox{k.upper()}">
      <Variant mode="AMBIENT" target="alpha" value="0"/>
      {rect(date_box(k), f'<Fill color="{DATE_BOX}"/>')}
    </PartDraw>"""))

    # Tippen auf die Mitte öffnet die App (Wunsch des Users 27.11.2026): eine fast durchsichtige
    # Fläche um den Mittelpunkt mit Launch; die Uhrzeit trägt dasselbe Ziel.
    add(f"""    <PartDraw x="{i(C - TAP_RADIUS)}" y="{i(C - TAP_RADIUS)}" width="{i(2 * TAP_RADIUS)}" height="{i(2 * TAP_RADIUS)}" name="TapCentre">
      <Ellipse x="0" y="0" width="{i(2 * TAP_RADIUS)}" height="{i(2 * TAP_RADIUS)}"><Fill color="#01000000"/></Ellipse>
      {LAUNCH}
    </PartDraw>""")

    # Zeiger: eine Umdrehung in 12 Stunden, 0 und 12 Uhr oben.
    add(f"""    <PartDraw x="0" y="0" width="{SIZE}" height="{SIZE}" pivotX="0.5" pivotY="0.5" name="Hand">
      <Variant mode="AMBIENT" target="alpha" value="{A_HAND}"/>
      <Transform target="angle" value="{HOUR_IN_TURN} * {f(DEG_PER_HOUR)}"/>
      <Line startX="{f(C)}" startY="{f(C)}" endX="{f(C)}" endY="{f(C - R - 4)}"><Stroke color="{HAND}" thickness="2" cap="ROUND"/></Line>
      <Ellipse x="{f(C - 4)}" y="{f(C - 4)}" width="8" height="8"><Fill color="{HAND}"/></Ellipse>
    </PartDraw>""")

    # Uhrzeit über dem Mittelpunkt (Grundlinie TIME_BASELINE wie in der App ohne Marke), Datum
    # rechts; Rahmen nur wach.
    ts = 22 * FONT_SCALE
    tw = text_width("00:00", ts)
    th = LINE * ts
    ttop = TIME_BASELINE * FONT_SCALE - ASCENT * ts
    add(f"""    <PartDraw x="0" y="0" width="{SIZE}" height="{SIZE}" name="Frames">
      <Variant mode="AMBIENT" target="alpha" value="0"/>
      <RoundRectangle x="{f(C - tw / 2 - FRAME_PAD_X)}" y="{f(C + ttop - FRAME_PAD_Y)}" width="{f(tw + 2 * FRAME_PAD_X)}" height="{f(th + 2 * FRAME_PAD_Y)}" cornerRadiusX="{f(FRAME_RADIUS)}" cornerRadiusY="{f(FRAME_RADIUS)}"><Stroke color="{FRAME_LINE}" thickness="1"/></RoundRectangle>
    </PartDraw>""")
    add(part_text("Time", C - tw / 2 - 4, C + ttop, tw + 8, th,
                  '<Template>%s:%s<Parameter expression="[HOUR_0_23_Z]"/><Parameter expression="[MINUTE_Z]"/></Template>',
                  ts, FRAME, ambient_alpha=A_FRAME, launch=True))
    templates = {"": f'<Upper><Template>%s %s<Parameter expression="{WEEKDAY}"/><Parameter expression="[DAY]"/></Template></Upper>'}
    for key, _, template, *_ in DATE_LANGS:
        templates[key] = f'<Template>{template}<Parameter expression="[DAY]"/><Parameter expression="{_W}"/></Template>'

    def date_part(k):
        dw = date_widths[k]
        frame = f"""    <PartDraw x="0" y="0" width="{SIZE}" height="{SIZE}" name="DateFrame{k.upper()}">
      <Variant mode="AMBIENT" target="alpha" value="0"/>
      {rect(date_box(k), f'<Stroke color="{FRAME_LINE}" thickness="1"/>')}
    </PartDraw>"""
        return frame + "\n" + part_text("Date" + k.upper(), C + DATE_X - dw / 2 - 4, C - dh / 2, dw + 8, dh,
                                         templates[k], ds, TEXT, ambient_alpha=A_TEXT)

    add(date_condition(date_part))

    # Kasten des Schritts einer Fahrt (Datenquelle Next step, LONG_TEXT): so weit unter dem
    # Mittelpunkt wie der Kasten der Uhrzeit darüber (ClockFace ohne Marke), Schritt und Nebenzeile
    # 20 Einheiten (× FONT_SCALE) von Grundlinie zu Grundlinie wie in der App. WFF kann Text nicht
    # messen: der Kasten hat eine feste Breite (STEP_BOX), zu lange Zeilen enden mit „…“. Ohne
    # Schritt fehlt der Kasten ganz.
    k = FONT_SCALE
    ss, us = 16 * k, 13 * k
    step_top = -(ttop + th + FRAME_PAD_Y) + FRAME_PAD_Y
    sub_base = step_top + ASCENT * ss + 20 * k
    sub_top = sub_base - ASCENT * us
    step_bottom = sub_top + LINE * us
    half = STEP_BOX / 2
    def step_text(name, y, size, expr, color, alpha, align="CENTER"):
        """Eine Zeile im Kasten; x und y im Komplikationsplatz (dessen linke obere Ecke = 0/0)."""
        return f"""        <PartText x="{i(FRAME_PAD_X)}" y="{i(y)}" width="{i(2 * half)}" height="{i(LINE * size)}" name="{name}">
          <Variant mode="AMBIENT" target="alpha" value="{alpha}"/>
          <Text align="{align}" ellipsis="TRUE">
            <Font family="antonio" size="{f(size)}" color="{color}"><Template>%s<Parameter expression="{expr}"/></Template></Font>
          </Text>
        </PartText>"""
    add(f"""    <ComplicationSlot x="{i(C - half - FRAME_PAD_X)}" y="{i(C + step_top - FRAME_PAD_Y)}" width="{i(2 * (half + FRAME_PAD_X))}" height="{i(step_bottom - step_top + 2 * FRAME_PAD_Y)}" slotId="4" name="Step" displayName="@string/slot_step" supportedTypes="LONG_TEXT EMPTY" isCustomizable="TRUE">
      <BoundingBox x="0" y="0" width="{i(2 * (half + FRAME_PAD_X))}" height="{i(step_bottom - step_top + 2 * FRAME_PAD_Y)}"/>
      <DefaultProviderPolicy defaultSystemProvider="EMPTY" defaultSystemProviderType="EMPTY" primaryProvider="org.lcarsng.clock/org.lcarsng.clock.complication.NextStepComplicationService" primaryProviderType="LONG_TEXT"/>
      <Complication type="LONG_TEXT">
        <PartDraw x="0" y="0" width="{i(2 * (half + FRAME_PAD_X))}" height="{i(step_bottom - step_top + 2 * FRAME_PAD_Y)}" name="StepFrame">
          <Variant mode="AMBIENT" target="alpha" value="0"/>
          <RoundRectangle x="0.5" y="0.5" width="{f(2 * (half + FRAME_PAD_X) - 1)}" height="{f(step_bottom - step_top + 2 * FRAME_PAD_Y - 1)}" cornerRadiusX="{f(FRAME_RADIUS)}" cornerRadiusY="{f(FRAME_RADIUS)}"><Stroke color="{FRAME_LINE}" thickness="1"/></RoundRectangle>
        </PartDraw>
{step_text("StepText", FRAME_PAD_Y, ss, "[COMPLICATION.TEXT]", FRAME, A_FRAME)}
{step_text("StepSub", FRAME_PAD_Y + sub_top - step_top, us, "[COMPLICATION.TITLE]", "#BFFEFEFE", A_TEXT)}
      </Complication>
      <Complication type="EMPTY"/>
    </ComplicationSlot>""")

    # Ganztägiges an derselben Stelle (Datenquelle All-day, LONG_TEXT, seit 06.12.2026): liefert nur,
    # solange kein Schritt gilt, darum nie zugleich mit dem Kasten des Schritts. Wie in der App
    # „● Titel“ je Zeile, beide Zeilen Schrift 14 und weiß, linksbündig (User 06.12.2026); WFF färbt
    # den Punkt nicht nach dem Kalender. Gleiche Breite wie der Schritt, Höhe für zwei Zeilen 14.
    ds_ = 14 * k
    day2_top = ASCENT * ds_ + 20 * k - ASCENT * ds_
    day_h = day2_top + LINE * ds_
    add(f"""    <ComplicationSlot x="{i(C - half - FRAME_PAD_X)}" y="{i(C + step_top - FRAME_PAD_Y)}" width="{i(2 * (half + FRAME_PAD_X))}" height="{i(day_h + 2 * FRAME_PAD_Y)}" slotId="5" name="AllDay" displayName="@string/slot_all_day" supportedTypes="LONG_TEXT EMPTY" isCustomizable="TRUE">
      <BoundingBox x="0" y="0" width="{i(2 * (half + FRAME_PAD_X))}" height="{i(day_h + 2 * FRAME_PAD_Y)}"/>
      <DefaultProviderPolicy defaultSystemProvider="EMPTY" defaultSystemProviderType="EMPTY" primaryProvider="org.lcarsng.clock/org.lcarsng.clock.complication.AllDayComplicationService" primaryProviderType="LONG_TEXT"/>
      <Complication type="LONG_TEXT">
        <PartDraw x="0" y="0" width="{i(2 * (half + FRAME_PAD_X))}" height="{i(day_h + 2 * FRAME_PAD_Y)}" name="AllDayFrame">
          <Variant mode="AMBIENT" target="alpha" value="0"/>
          <RoundRectangle x="0.5" y="0.5" width="{f(2 * (half + FRAME_PAD_X) - 1)}" height="{f(day_h + 2 * FRAME_PAD_Y - 1)}" cornerRadiusX="{f(FRAME_RADIUS)}" cornerRadiusY="{f(FRAME_RADIUS)}"><Stroke color="{FRAME_LINE}" thickness="1"/></RoundRectangle>
        </PartDraw>
{step_text("AllDayText", FRAME_PAD_Y, ds_, "[COMPLICATION.TEXT]", TEXT, A_TEXT, "START")}
{step_text("AllDaySub", FRAME_PAD_Y + day2_top, ds_, "[COMPLICATION.TITLE]", TEXT, A_TEXT, "START")}
      </Complication>
      <Complication type="EMPTY"/>
    </ComplicationSlot>""")

    body = "\n".join(out)
    xml = f"""<?xml version="1.0" encoding="utf-8"?>
<!-- Erzeugt von watchface/tools/watchface.py — nicht von Hand ändern. -->
<WatchFace width="{SIZE}" height="{SIZE}" clipShape="CIRCLE">
  <Metadata key="CLOCK_TYPE" value="ANALOG"/>
  <Metadata key="PREVIEW_TIME" value="17:20:00"/>
{accent_config()}
  <Scene backgroundColor="#FF000000">
{body}
  </Scene>
</WatchFace>
"""
    OUT_XML.write_text(xml, encoding="utf-8")
    print(f"{OUT_XML.relative_to(ROOT)}: {len(xml)} Zeichen; Uhrzeit oben {ttop:.1f}, Schritt ab {step_top:.1f} Einheiten")


if __name__ == "__main__":
    build()
