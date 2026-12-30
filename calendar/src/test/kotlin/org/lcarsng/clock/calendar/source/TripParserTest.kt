package org.lcarsng.clock.calendar.source

import org.junit.Assert.assertEquals
import org.junit.Test
import org.lcarsng.clock.calendar.Journey
import org.lcarsng.clock.calendar.Leg

/**
 * Fahrt-Leser (Port von lcars_calendar/src/Trip, Plan docs/plaene/2026-11-29_plan-uhr-datenquelle-handykalender.md,
 * Phase 1). Die Beschreibungen haben den Aufbau echter Termine der vier Anbieter, Adressen ersetzt;
 * die erwarteten Etappen hat Trip::parse() der Site am 29.11.2026 ausgerechnet. Ändert sich ein Leser
 * auf der Site, hier nachziehen.
 */
class TripParserTest {

    private fun check(text: String, start: Long, end: Long, expected: Journey?, span: Pair<Long, Long>?) {
        val got = TripParser.parse(text, start, end)
        assertEquals(expected, got)
        if (got != null) assertEquals(span, TripParser.span(got, start, end))
    }

    @Test
    fun vrsApp() = check(
        """
Abfahrt Sa, 28.11.2026, 20:34 Uhr
Ab: Musterweg 1, 53111 Bonn
Nach: Tannenbusch Süd, Bonn
Umstiege: 1

1) Fussweg (Dauer: 13 min)
ab Musterweg 1, 53111 Bonn
an Konrad-Adenauer-Platz (Bahnsteig A), Bonn - Musterdorf

2) Linie 66, Richtung: Bonn Hbf
20:34 ab Konrad-Adenauer-Platz (Bahnsteig A), Bonn - Musterdorf
20:42 an Bonn Hauptbahnhof (U) (Gleis U4a), Bonn

3) Fussweg (Dauer: 3 min)
ab Bonn Hauptbahnhof (U) (Gleis U4a), Bonn
an Bonn Hauptbahnhof (U) (Gleis U1), Bonn

4) Linie 16, Richtung: Köln-Niehl
20:48 ab Bonn Hauptbahnhof (U) (Gleis U1), Bonn
20:53 an Tannenbusch Süd (Gleis 1), Bonn

Rheinlandtarif
Einzelticket Preisstufe 1b: 4,00 €
        """.trimIndent(),
        1795898040,
        1795899180,
        Journey(
            listOf(
                Leg(1795897260, 1795898040, "walk", "", "", "Musterweg 1", ""),
                Leg(1795898040, 1795898520, "ride", "66", "Bonn Hbf", "Konrad-Adenauer-Platz", "A"),
                Leg(1795898520, 1795898700, "walk", "", "", "Bonn Hauptbahnhof (U)", "U4a"),
                Leg(1795898880, 1795899180, "ride", "16", "Köln-Niehl", "Bonn Hauptbahnhof (U)", "U1"),
            ),
            "Tannenbusch Süd",
        ),
        1795897260L to 1795899180L,
    )

    @Test
    fun googleTakt() = check(
        """
9 min zu Fuß (600 m)


Linie 62 in Richtung Bonn Hbf von Musterdorf Rathaus nehmen (Abfahrt im 15 min-Takt) und hier aussteigen: Thomas-Mann-Straße (8 min, 4 Haltestellen)


2 min zu Fuß (90 m)


Linie 16 in Richtung Köln-Niehl von Bonn Hauptbahnhof nehmen (Abfahrt im 15 min-Takt) und hier aussteigen: Tannenbusch Mitte (8 min, 4 Haltestellen)


10 min zu Fuß (650 m)


Ankunft bei Tannenbusch Mitte


https://goo.gl/maps/beispiel
        """.trimIndent(),
        1795954860,
        1795957440,
        Journey(
            listOf(
                Leg(1795954860, 1795955400, "walk", "", "", "", ""),
                Leg(1795955400, 1795955880, "ride", "62", "Bonn Hbf", "Musterdorf Rathaus", ""),
                Leg(1795955880, 1795956000, "walk", "", "", "Thomas-Mann-Straße", ""),
                Leg(1795956360, 1795956840, "ride", "16", "Köln-Niehl", "Bonn Hauptbahnhof", ""),
                Leg(1795956840, 1795957440, "walk", "", "", "Tannenbusch Mitte", ""),
            ),
            "Tannenbusch Mitte",
        ),
        1795954860L to 1795957440L,
    )

    @Test
    fun googleZeit() = check(
        """
10 min zu Fuß (650 m)

Linie N8 in Richtung Oberkassel von Rudolf-Hahn-Str. mit Abfahrt um 01:14 nehmen und hier aussteigen: Bonn Hauptbahnhof (ZOB) (Bussteig D2) (9 min, 6 Haltestellen)

3 min zu Fuß (200 m)

Ankunft bei Bonn Hauptbahnhof
        """.trimIndent(),
        1795741440,
        1795742760,
        Journey(
            listOf(
                Leg(1795741440, 1795742040, "walk", "", "", "", ""),
                Leg(1795742040, 1795742580, "ride", "N8", "Oberkassel", "Rudolf-Hahn-Str.", ""),
                Leg(1795742580, 1795742760, "walk", "", "", "Bonn Hauptbahnhof (ZOB)", "D2"),
            ),
            "Bonn Hauptbahnhof",
        ),
        1795741440L to 1795742760L,
    )

    /**
     * Google Maps mit englischer Oberfläche: echter Eintrag vom 29.11.2026 („Travel to Tannenbusch
     * Mitte“, 21:49:08–22:34:09), zwei Linien im Takt. Gleiche Fahrt wie googleTakt auf Deutsch.
     */
    @Test
    fun googleEnglischTakt() {
        val start = 1795988948L
        val end = 1795991649L
        val english = """
Walk 8 min (550 m)


Take 62 Bonn Hbf from Bonn Betriebshof Musterdorf, leaves every 15 min, get off at Thomas-Mann-Straße (11 min, 7 stops)


Walk 2 min (90 m)


Take 16 Köln-Niehl from Bonn Hauptbahnhof, leaves every 15 min, get off at Tannenbusch Mitte (8 min, 4 stops)


Walk 10 min (650 m)


Arrive at Tannenbusch Mitte


https://goo.gl/maps/beispiel
            """.trimIndent()
        check(
            english,
            start,
            end,
            Journey(
                listOf(
                    Leg(1795988948, 1795989428, "walk", "", "", "", ""),
                    Leg(1795989428, 1795990088, "ride", "62", "Bonn Hbf", "Bonn Betriebshof Musterdorf", ""),
                    Leg(1795990088, 1795990208, "walk", "", "", "Thomas-Mann-Straße", ""),
                    Leg(1795990569, 1795991049, "ride", "16", "Köln-Niehl", "Bonn Hauptbahnhof", ""),
                    Leg(1795991049, 1795991649, "walk", "", "", "Tannenbusch Mitte", ""),
                ),
                "Tannenbusch Mitte",
            ),
            start to end,
        )
        sameAsGerman(
            english,
            """
8 min zu Fuß (550 m)

Linie 62 in Richtung Bonn Hbf von Bonn Betriebshof Musterdorf nehmen (Abfahrt im 15 min-Takt) und hier aussteigen: Thomas-Mann-Straße (11 min, 7 Haltestellen)

2 min zu Fuß (90 m)

Linie 16 in Richtung Köln-Niehl von Bonn Hauptbahnhof nehmen (Abfahrt im 15 min-Takt) und hier aussteigen: Tannenbusch Mitte (8 min, 4 Haltestellen)

10 min zu Fuß (650 m)

Ankunft bei Tannenbusch Mitte
            """.trimIndent(),
            start,
            end,
        )
    }

    /**
     * Google Maps englisch, echter Eintrag vom 29.11.2026 („Travel to Köln Hauptbahnhof“,
     * 21:51:26–22:59:00): Straßenbahn im Takt, dann S-Bahn mit Uhrzeit im 12-h-Format; vor „PM“
     * steht wie bei Android U+202F. Die Abfahrt der S12 (22:01) liegt vor dem, was der Termin
     * erlaubt; die Etappen davor beginnen darum vor dem Termin (wie auf Deutsch).
     */
    @Test
    fun googleEnglischUhrzeit() {
        val start = 1795989086L
        val end = 1795993140L
        val english = """
Walk 11 min (750 m)


Take 66 Siegburg Bf from Bonn Konrad-Adenauer-Platz, leaves every 15 min, get off at Siegburg Bf (17 min, 11 stops)


Walk 1 min (40 m)


Take S12 Köln-Ehrenfeld from Siegburg, departing at 10:01${'\u202F'}PM, get off at Köln Hauptbahnhof (31 min, 9 stops)


Arrive at Köln Hauptbahnhof
            """.trimIndent()
        check(
            english,
            start,
            end,
            Journey(
                listOf(
                    Leg(1795987920, 1795988580, "walk", "", "", "", ""),
                    Leg(1795988580, 1795989600, "ride", "66", "Siegburg Bf", "Bonn Konrad-Adenauer-Platz", ""),
                    Leg(1795989600, 1795989660, "walk", "", "", "Siegburg Bf", ""),
                    Leg(1795989660, 1795991520, "ride", "S12", "Köln-Ehrenfeld", "Siegburg", ""),
                ),
                "Köln Hauptbahnhof",
            ),
            1795987920L to end,
        )
        sameAsGerman(
            english,
            """
11 min zu Fuß (750 m)

Linie 66 in Richtung Siegburg Bf von Bonn Konrad-Adenauer-Platz nehmen (Abfahrt im 15 min-Takt) und hier aussteigen: Siegburg Bf (17 min, 11 Haltestellen)

1 min zu Fuß (40 m)

Linie S12 in Richtung Köln-Ehrenfeld von Siegburg mit Abfahrt um 22:01 nehmen und hier aussteigen: Köln Hauptbahnhof (31 min, 9 Haltestellen)

Ankunft bei Köln Hauptbahnhof
            """.trimIndent(),
            start,
            end,
        )
    }

    /**
     * Englische Form mit ausgedachten Werten: Zug mit Nummer („ICE 129“ ist die Linie, nicht „ICE“),
     * Dauer über eine Stunde („1 hr 47 min“), Linie ohne Richtung, Uhrzeit nach Mitternacht (AM).
     */
    @Test
    fun googleEnglischZug() = check(
        """
Take ICE 129 Berlin Hbf from Siegburg/Bonn, departing at 11:42 PM, get off at Kassel-Wilhelmshöhe (1 hr 47 min, 3 stops)

Take 611 from Kassel-Wilhelmshöhe, departing at 1:35 AM, get off at Rathaus (6 min, 4 stops)

Arrive at Rathaus
        """.trimIndent(),
        1796082000,
        1796088060,
        Journey(
            listOf(
                Leg(1796082120, 1796088540, "ride", "ICE 129", "Berlin Hbf", "Siegburg/Bonn", ""),
                Leg(1796088900, 1796089260, "ride", "611", "", "Kassel-Wilhelmshöhe", ""),
            ),
            "Rathaus",
        ),
        1796082000L to 1796089260L,
    )

    /**
     * VRS-App mit Echtzeit, echter Eintrag vom 30.12.2026 (Datum, Orte und Linie ersetzt): kurz vor der
     * Abfahrt gespeichert, nennt sie die erwartete Uhrzeit und dahinter die aus dem Fahrplan. Es gilt die
     * erwartete. Bis dahin war so eine Fahrt nur ein gewöhnlicher Termin.
     */
    @Test
    fun vrsAppEchtzeit() = check(
        """
Abfahrt Mi, 02.12.2026, 17:22 Uhr
Ab: Musterweg 1, 53111 Bonn
Nach: Tannenbusch Süd, Bonn
Umstiege: 1

1) Fussweg (Dauer: 10 min)
ab Musterweg 1, 53111 Bonn
an Musterdorf Rathaus, Bonn

2) Linie 612, Richtung: Musterberg
17:23 (laut Fahrplan: 17:22) ab Musterdorf Rathaus, Bonn
17:34 (laut Fahrplan: 17:35) an Bonn Hauptbahnhof (ZOB) (Bussteig D2), Bonn

3) Fussweg (Dauer: 6 min)
ab Bonn Hauptbahnhof (ZOB) (Bussteig D2), Bonn
an Bonn Hauptbahnhof (U) (Gleis U1), Bonn

4) Linie 16, Richtung: Niehl Sebastianstr.
17:42 ab Bonn Hauptbahnhof (U) (Gleis U1), Bonn
17:47 an Tannenbusch Süd (Gleis 1), Bonn

Rheinlandtarif
Einzelticket Preisstufe 1b: 4,00 €

Abgerufen in der VRS-App am 02.12.2026, 17:10 Uhr
        """.trimIndent(),
        1796232120,
        1796233620,
        Journey(
            listOf(
                Leg(1796231580, 1796232180, "walk", "", "", "Musterweg 1", ""),
                Leg(1796232180, 1796232840, "ride", "612", "Musterberg", "Musterdorf Rathaus", ""),
                Leg(1796232840, 1796233200, "walk", "", "", "Bonn Hauptbahnhof (ZOB)", "D2"),
                Leg(1796233320, 1796233620, "ride", "16", "Niehl Sebastianstr.", "Bonn Hauptbahnhof (U)", "U1"),
            ),
            "Tannenbusch Süd",
        ),
        1796231580L to 1796233620L,
    )

    @Test
    fun vrsAppKlammerOhneUhrzeit() {
        // Nur eine Uhrzeit in der Klammer ist der Fahrplan; anderes ist unbekannt, lieber keine Fahrt.
        val text = "1) Linie 612, Richtung: Musterberg\n17:23 (unbekannt) ab Musterdorf Rathaus, Bonn\n17:34 an Bonn Hauptbahnhof (ZOB), Bonn\n"
        assertEquals(null, TripParser.parse(text, 1796232120, 1796233620))
    }

    /**
     * VRS-App englisch, echter Eintrag vom 29.11.2026 (Adresse ersetzt), 30.11.2026 10:15–11:17:
     * Straßenbahn, Regionalbahn, Stadtbahn mit drei Fußwegen. Steige bleiben deutsch.
     */
    @Test
    fun vrsAppEnglisch() {
        val start = 1796033700L
        val end = 1796037420L
        val english = """
Departure: Mon, 11/30/2026, 10:15 am
From: Musterweg 1, 53111 Bonn
To: Zoo/Flora, Köln-Riehl
Changes: 2

1) Walk (Duration: 10 min)
from Musterweg 1, 53111 Bonn
to Musterdorf Rathaus, Bonn

2) Line 62, Direction: Quirinusplatz
10:15 from Musterdorf Rathaus, Bonn
10:26 to Bonn Hauptbahnhof (Tram) (Bahnsteig G), Bonn

3) Walk (Duration: 2 min)
from Bonn Hauptbahnhof (Tram) (Bahnsteig G), Bonn
to Bonn Hbf (Gleis 1), Bonn

4) Line RB26, Direction: Köln Messe/Deutz Bf
10:33 from Bonn Hbf (Gleis 1), Bonn
11:02 to Köln Hbf (Gleis 1), Köln

5) Walk (Duration: 4 min)
from Köln Hbf (Gleis 1), Köln
to Dom/Hbf (U) (Gleis 1), Köln

6) Line 18, Direction: Buchheim
11:11 from Dom/Hbf (U) (Gleis 1), Köln
11:17 to Zoo/Flora (Gleis 1), Köln - Riehl

Rheinlandtarif
Einzelticket Preisstufe 3: 13,90 €

Retrieved in the VRS app on 11/29/2026, 9:51 pm
        """.trimIndent()
        check(
            english,
            start,
            end,
            Journey(
                listOf(
                    Leg(1796033100, 1796033700, "walk", "", "", "Musterweg 1", ""),
                    Leg(1796033700, 1796034360, "ride", "62", "Quirinusplatz", "Musterdorf Rathaus", ""),
                    Leg(1796034360, 1796034480, "walk", "", "", "Bonn Hauptbahnhof (Tram)", "G"),
                    Leg(1796034780, 1796036520, "ride", "RB26", "Köln Messe/Deutz Bf", "Bonn Hbf", "1"),
                    Leg(1796036520, 1796036760, "walk", "", "", "Köln Hbf", "1"),
                    Leg(1796037060, 1796037420, "ride", "18", "Buchheim", "Dom/Hbf (U)", "1"),
                ),
                "Zoo/Flora",
            ),
            1796033100L to end,
        )
        sameAsGerman(
            english,
            """
Abfahrt Mo, 30.11.2026, 10:15 Uhr
Ab: Musterweg 1, 53111 Bonn
Nach: Zoo/Flora, Köln-Riehl
Umstiege: 2

1) Fussweg (Dauer: 10 min)
ab Musterweg 1, 53111 Bonn
an Musterdorf Rathaus, Bonn

2) Linie 62, Richtung: Quirinusplatz
10:15 ab Musterdorf Rathaus, Bonn
10:26 an Bonn Hauptbahnhof (Tram) (Bahnsteig G), Bonn

3) Fussweg (Dauer: 2 min)
ab Bonn Hauptbahnhof (Tram) (Bahnsteig G), Bonn
an Bonn Hbf (Gleis 1), Bonn

4) Linie RB26, Richtung: Köln Messe/Deutz Bf
10:33 ab Bonn Hbf (Gleis 1), Bonn
11:02 an Köln Hbf (Gleis 1), Köln

5) Fussweg (Dauer: 4 min)
ab Köln Hbf (Gleis 1), Köln
an Dom/Hbf (U) (Gleis 1), Köln

6) Linie 18, Richtung: Buchheim
11:11 ab Dom/Hbf (U) (Gleis 1), Köln
11:17 an Zoo/Flora (Gleis 1), Köln - Riehl

Abgerufen in der VRS-App am 29.11.2026, 21:51 Uhr
            """.trimIndent(),
            start,
            end,
        )
    }

    /**
     * DB Navigator englisch, echter Eintrag vom 29.11.2026, 30.11.2026 22:08–23:21: zwei Busse und
     * S-Bahn; Richtung und Ankunft beide „To“, Steige „Bus stop D“, „Platform 1“.
     */
    @Test
    fun dbEnglisch() {
        val start = 1796076480L
        val end = 1796080860L
        val english = """
Musterdorf Musterplatz, Bonn → Köln/Bonn Flughafen
30.11.2026

Bus 607
To Ramersdorf, Bonn
From 22:08 Musterdorf Musterplatz, Bonn
To 22:16 Ramersdorf, Bonn, Bus stop D

Bus RE8
To Bahnhof, Troisdorf
From 22:25 Ramersdorf, Bonn, Bus stop C
To 22:44 Bahnhof, Troisdorf, Bus stop C

S19
To Düren
From 23:11 Troisdorf, Platform 1
To 23:21 Köln/Bonn Flughafen, Platform 1

Transfers: 2
Duration: 1h 15min

Errors and omissions excepted. Timetable subject to change. Please check the current timetable in the DB Navigator app shortly before your journey: https://int.bahn.de/en/buchung/start?vbid=beispiel
        """.trimIndent()
        check(
            english,
            start,
            end,
            Journey(
                listOf(
                    Leg(1796076480, 1796076960, "ride", "Bus 607", "Ramersdorf, Bonn", "Musterdorf Musterplatz", ""),
                    Leg(1796077500, 1796078640, "ride", "Bus RE8", "Bahnhof, Troisdorf", "Ramersdorf", "C"),
                    Leg(1796080260, 1796080860, "ride", "S19", "Düren", "Troisdorf", "1"),
                ),
                "Köln/Bonn Flughafen",
            ),
            start to end,
        )
        sameAsGerman(
            english,
            """
Musterdorf Musterplatz, Bonn → Köln/Bonn Flughafen
30.11.2026

Bus 607
Nach Ramersdorf, Bonn
Ab 22:08 Musterdorf Musterplatz, Bonn
An 22:16 Ramersdorf, Bonn, Bussteig D

Bus RE8
Nach Bahnhof, Troisdorf
Ab 22:25 Ramersdorf, Bonn, Bussteig C
An 22:44 Bahnhof, Troisdorf, Bussteig C

S19
Nach Düren
Ab 23:11 Troisdorf, Gleis 1
An 23:21 Köln/Bonn Flughafen, Gleis 1

Umstiege: 2
Dauer: 1h 15min
            """.trimIndent(),
            start,
            end,
        )
    }

    /** Prüft den Test selbst: die deutsche Fassung derselben Fahrt (erprobter Weg) ergibt dieselbe Fahrt. */
    private fun sameAsGerman(english: String, german: String, start: Long, end: Long) {
        val fromGerman = TripParser.parse(german, start, end)
        assertEquals(fromGerman != null, true)
        assertEquals(fromGerman, TripParser.parse(english, start, end))
    }

    @Test
    fun db() = check(
        """
Musterdorf Konrad-Adenauer-Platz, Bonn → Musterstadt
30.11.2026

STR 66
Nach Siegburg Bahnhof
Ab 12:14 Musterdorf Konrad-Adenauer-Platz, Bonn, Bussteig A
An 12:32 Siegburg Bahnhof, Bussteig 11

ICE 1517
Nach Frankfurt(Main)Hbf
Ab 12:43 Siegburg/Bonn, Gleis 6
An 13:34 Frankfurt(M) Flughafen Fernbf, Gleis Fern 4

RB87 (24085)
Nach Eschwege
Ab 16:14 Göttingen, Gleis 5
An 16:40 Musterstadt, Gleis 2

Umstiege: 2
Dauer: 4h 26min
        """.trimIndent(),
        1796040840,
        1796056800,
        Journey(
            listOf(
                Leg(1796040840, 1796041920, "ride", "STR 66", "Siegburg Bahnhof", "Musterdorf Konrad-Adenauer-Platz", "A"),
                Leg(1796042580, 1796045640, "ride", "ICE 1517", "Frankfurt(Main)Hbf", "Siegburg/Bonn", "6"),
                Leg(1796055240, 1796056800, "ride", "RB87", "Eschwege", "Göttingen", "5"),
            ),
            "Musterstadt",
        ),
        1796040840L to 1796056800L,
    )

    /**
     * vrs.de auf Englisch (echter Eintrag vom 01.12.2026, Orte unkenntlich): „dep“/„arr“, „(Walk)“,
     * „(Line: …, Direction: …)“; hinter „arr“ wie deutsch alle bisherigen Halte aneinander. Die 66
     * kommt laut Export um 12:59 an, wenn sie abfährt (so im Export, die Etappe dauert 0 Minuten).
     */
    @Test
    fun vrsWebEnglisch() = check(
        """
Musterweg, Bonn - Musterdorf » Köln Messe/Deutz Bf (Gleis 5), Köln - Deutz
Date: 12/01/2026
---
dep 12:40 Musterweg, Bonn - Musterdorf (Walk)
arr 12:47 Köln Messe/Deutz Bf (Gleis 5), Köln - DeutzGoetheallee, Bonn - Musterdorf

dep 12:47 Goetheallee, Bonn - Musterdorf(Line: 606, Direction: Hardtberg Klinikum)
arr 12:49 Köln Messe/Deutz Bf (Gleis 5), Köln - DeutzGoetheallee, Bonn - MusterdorfKonrad-Adenauer-Platz (Bussteig F), Bonn - Musterdorf

dep 12:57 Konrad-Adenauer-Platz (Bussteig F), Bonn - Musterdorf (Walk)
arr 12:59 Köln Messe/Deutz Bf (Gleis 5), Köln - DeutzGoetheallee, Bonn - MusterdorfKonrad-Adenauer-Platz (Bussteig F), Bonn - MusterdorfKonrad-Adenauer-Platz (Bahnsteig A), Bonn - Musterdorf

dep 12:59 Konrad-Adenauer-Platz (Bahnsteig A), Bonn - Musterdorf(Line: 66, Direction: Siegburg Bf)
arr 12:59 Köln Messe/Deutz Bf (Gleis 5), Köln - DeutzGoetheallee, Bonn - MusterdorfKonrad-Adenauer-Platz (Bussteig F), Bonn - MusterdorfKonrad-Adenauer-Platz (Bahnsteig A), Bonn - MusterdorfSiegburg Bf (U) (Gleis 11), Siegburg

dep 13:14 Siegburg Bf (U) (Gleis 11), Siegburg (Walk)
arr 13:16 Köln Messe/Deutz Bf (Gleis 5), Köln - DeutzGoetheallee, Bonn - MusterdorfKonrad-Adenauer-Platz (Bussteig F), Bonn - MusterdorfKonrad-Adenauer-Platz (Bahnsteig A), Bonn - MusterdorfSiegburg Bf (U) (Gleis 11), SiegburgSiegburg/Bonn (Gleis 1), Siegburg

dep 13:16 Siegburg/Bonn (Gleis 1), Siegburg(Line: RE9, Direction: Aachen Hbf)
arr 13:33 Köln Messe/Deutz Bf (Gleis 5), Köln - DeutzGoetheallee, Bonn - MusterdorfKonrad-Adenauer-Platz (Bussteig F), Bonn - MusterdorfKonrad-Adenauer-Platz (Bahnsteig A), Bonn - MusterdorfSiegburg Bf (U) (Gleis 11), SiegburgSiegburg/Bonn (Gleis 1), SiegburgKöln Messe/Deutz Bf (Gleis 5), Köln - Deutz

---
Duration: 53 min, Changes: 2

All information is issued without liability. All rights to make timetable changes reserved. Please check the current timetable shortly before travel.
        """.trimIndent(),
        1796128855,
        1796131980,
        Journey(
            listOf(
                Leg(1796128855, 1796129220, "walk", "", "", "Musterweg", ""),
                Leg(1796129220, 1796129340, "ride", "606", "Hardtberg Klinikum", "Goetheallee", ""),
                Leg(1796129820, 1796129940, "walk", "", "", "Konrad-Adenauer-Platz", "F"),
                Leg(1796129940, 1796129940, "ride", "66", "Siegburg Bf", "Konrad-Adenauer-Platz", "A"),
                Leg(1796130840, 1796130960, "walk", "", "", "Siegburg Bf (U)", "11"),
                Leg(1796130960, 1796131980, "ride", "RE9", "Aachen Hbf", "Siegburg/Bonn", "1"),
            ),
            "Köln Messe/Deutz Bf",
        ),
        1796128855L to 1796131980L,
    )

    @Test
    fun vrsWebMitternacht() = check(
        """
Musterweg, Bonn - Musterdorf » Musterhof, Bonn
Datum: 27.11.2026
---
ab 23:50 Musterweg, Bonn - Musterdorf (Fußweg)
an 23:57 Rudolf-Hahn-Str., Bonn - Musterdorf

ab 23:57 Rudolf-Hahn-Str., Bonn - Musterdorf(Linie: N8, Richtung: Oberkassel)
an 00:23 Bonn Hauptbahnhof (ZOB) (Bussteig D2), Bonn

ab 00:33 Bonn Hauptbahnhof (ZOB) (Bussteig D2), Bonn (Fußweg)
an 00:38 Musterhof, Bonn
        """.trimIndent(),
        1795737000,
        1795739880,
        Journey(
            listOf(
                Leg(1795737000, 1795737420, "walk", "", "", "Musterweg", ""),
                Leg(1795737420, 1795738980, "ride", "N8", "Oberkassel", "Rudolf-Hahn-Str.", ""),
                Leg(1795739580, 1795739880, "walk", "", "", "Bonn Hauptbahnhof (ZOB)", "D2"),
            ),
            "Musterhof",
        ),
        1795737000L to 1795739880L,
    )

    @Test
    fun html() = check(
        """
Linie 62 in Richtung Bonn Hbf von Musterdorf Rathaus mit Abfahrt um 09:05 nehmen und hier aussteigen: Bertha-von-Suttner-Platz (6 min, 3 Haltestellen)<br><br>4&nbsp;min zu Fuß (300&nbsp;m)<br><br>Ankunft bei Stadthaus &amp; Markt
        """.trimIndent(),
        1796029500,
        1796030100,
        Journey(
            listOf(
                Leg(1796029500, 1796029860, "ride", "62", "Bonn Hbf", "Musterdorf Rathaus", ""),
                Leg(1796029860, 1796030100, "walk", "", "", "Bertha-von-Suttner-Platz", ""),
            ),
            "Stadthaus & Markt",
        ),
        1796029500L to 1796030100L,
    )

    @Test
    fun unbekannt() = check(
        """
Treffen mit Freunden
Bitte Kuchen mitbringen
        """.trimIndent(),
        1796050800,
        1796058000,
        null,
        null,
    )

    @Test
    fun googleFremdeZeile() = check(
        """
5 min zu Fuß (300 m)

Fahrrad 10 min

Ankunft bei Rathaus
        """.trimIndent(),
        1796050800,
        1796052000,
        null,
        null,
    )

    @Test
    fun dauern() {
        assertEquals(14, TripText.minutes("14 min"))
        assertEquals(65, TripText.minutes("1 Std. 5 Min."))
        assertEquals(65, TripText.minutes("1 h 5 min"))
        assertEquals(65, TripText.minutes("1 hr 5 min"))
        assertEquals(125, TripText.minutes("2 hrs 5 min"))
        assertEquals(266, TripText.minutes("4h 26min"))
        assertEquals(null, TripText.minutes("ca. 5 min"))
        assertEquals(null, TripText.minutes(""))
        // Unsinnig große Zahlen: keine Dauer, kein Absturz und kein Überlauf (30.12.2026).
        assertEquals(null, TripText.minutes("99999999999 min"))
        assertEquals(null, TripText.minutes("99999999999999999999 h 5 min"))
        assertEquals(null, TripText.minutes("40000000 h"))
    }

    @Test
    fun haltestellen() {
        assertEquals("Bonn Hauptbahnhof (ZOB)" to "C3", TripText.stop("Bonn Hauptbahnhof (ZOB) (Bussteig C3), Bonn"))
        assertEquals("Siegburg/Bonn" to "6", TripText.stop("Siegburg/Bonn, Gleis 6"))
        assertEquals("Frankfurt(M) Flughafen Fernbf" to "Fern 4", TripText.stop("Frankfurt(M) Flughafen Fernbf, Gleis Fern 4"))
        assertEquals("Musterstr. 7" to "", TripText.stop("Musterstr. 7, 53111 Bonn"))
        assertEquals("Ramersdorf" to "C", TripText.stop("Ramersdorf, Bonn, Bus stop C"))
        assertEquals("Troisdorf" to "1", TripText.stop("Troisdorf, Platform 1"))
    }

    @Test
    fun ohneBeschreibung() {
        assertEquals(null, TripParser.parse("  ", 0, 3_600))
    }

    /** Eine Fahrt des DB Navigators von 12:14 bis 12:50 am 30.12.2026, Termin um by Minuten verschoben. */
    private fun moved(by: Int, longer: Int = 0): Journey? {
        val start = 1798632840L + by * 60
        return TripParser.parse("STR 66\nNach Siegburg\nAb 12:14 Bonn Hbf\nAn 12:50 Siegburg/Bonn\n", start, start + (36 + longer) * 60)
    }

    @Test
    fun verschobenerTerminIstKeineFahrtMehr() {
        // Wie gespeichert, und mit Puffer davor und danach: die Zeiten passen.
        assertEquals(1, moved(0)?.legs?.size)
        assertEquals(1, moved(-60, longer = 120)?.legs?.size)
        // Bis zu einer halben Stunde daneben kommt bei echten Einträgen vor (googleEnglischUhrzeit).
        assertEquals(1, moved(30)?.legs?.size)
        assertEquals(1, moved(-30)?.legs?.size)
        // Auf eine andere Uhrzeit oder einen anderen Tag kopiert: die Beschreibung nennt die alten Zeiten.
        // Bis 30.12.2026 reichte der Bogen dann von der alten bis zur neuen Zeit.
        assertEquals(null, moved(31))
        assertEquals(null, moved(-31))
        assertEquals(null, moved(5 * 60))
        assertEquals(null, moved(-3 * 60))
        // Ein anderer Tag, dieselbe Uhrzeit: weiter eine Fahrt (der Text nennt hier kein Datum).
        assertEquals(1, moved(24 * 60)?.legs?.size)
    }

    @Test
    fun abfahrtVorMitternachtTerminDanach() {
        // Termin ab 00:05, Text ab 23:55: bis 30.12.2026 Etappen erst am folgenden Abend.
        val start = 1798588800L + 5 * 60
        val text = "ab 23:55 A (Fußweg)\nan 00:10 B\nab 00:12 B (Linie: 66, Richtung: C)\nan 00:30 C\n» C"
        assertEquals(null, TripParser.parse(text, start, start + 25 * 60))
    }
}
