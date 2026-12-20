#!/usr/bin/env python3
"""
Erzeugt aus icons.py und dem Katalog unten:
  server/public/icons/<name>.svg          Bilder für die Website
  server/public/catalog.js                Katalog + Zuordnung Artikel → Bild (Website)
  android/app/src/main/res/drawable/item_<name>.xml   Vektorbilder für Android
  android/app/src/main/java/de/einkaufszettel/app/Catalog.kt   Katalog (Android)

Aufruf aus dem Projektordner: python3 tools/icons/build.py
"""
import json
import os
import sys

sys.path.insert(0, os.path.dirname(__file__))
from icons import ICONS  # noqa: E402

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), '..', '..'))

# Zusätzliche Suchbegriffe (Schweizer Bezeichnungen) für vorhandene Bilder
EXTRA_KEYWORDS = {
    'sahne': ['rahm', 'halbrahm', 'vollrahm', 'kaffeerahm', 'doppelrahm', 'sauerrahm', 'saucenhalbrahm'],
    'haehnchen': ['pouletschenkel', 'pouletflügeli', 'chicken wings', 'drumsticks', 'trute'],
    'hackfleisch': ['gehacktes', 'hackfleisch'],
    'fleisch': ['fleisch', 'grillfleisch'],
    'schinken': ['bündnerfleisch', 'buendnerfleisch', 'trockenfleisch', 'rohschinken', 'hinterschinken', 'mostbröckli'],
    'wurst': ['bratwurst', 'kalbsbratwurst', 'wienerli', 'salsiz', 'salami'],
    'broetchen': ['weggli', 'bürli', 'buerli', 'mutschli', 'silserli', 'tessinerbrot'],
    'brot': ['ruchbrot', 'halbweissbrot', 'bauernbrot', 'weissbrot', 'pfünderli'],
    'kartoffel': ['härdöpfel', 'haerdoepfel', 'rösti', 'roesti', 'gschwellti'],
    'salat': ['nüsslisalat', 'nuesslisalat', 'nüssler', 'kopfsalat', 'lollo', 'chicorée', 'federkohl'],
    'muesli': ['müesli', 'birchermüesli', 'bircher'],
    'saft': ['süssmost', 'suessmost', 'most', 'apfelschorle', 'orangensaft'],
    'wasser': ['mineral', 'mineralwasser', 'sprudel'],
    'muellbeutel': ['abfallsack', 'abfallsäcke', 'gebührensack', 'kehrichtsack', 'gebührensäcke'],
    'spuelmittel': ['abwaschmittel', 'geschirrspülmittel', 'abwaschtabs', 'allzweckreiniger'],
    'kuechenrolle': ['haushaltpapier', 'haushaltrolle'],
    'kaffee': ['kafi', 'kaffeebohnen', 'kaffeekapseln'],
    'eis': ['glace', 'glacé', 'rahmglace', 'cornet'],
    'chili': ['peperoncini', 'chilischote'],
    'paprika': ['peperoni'],
    'kaese': ['gruyère', 'gruyere', 'appenzeller', 'tilsiter', 'sbrinz', 'vacherin', 'tête de moine', 'reibkäse', 'hobelkäse', 'mozzarella'],
    'kuchen': ['wähe', 'waehe', 'kuchen', 'torte', 'cremeschnitte', 'nussgipfel'],
    'kekse': ['guetzli', 'biskuits', 'mailänderli', 'brunsli', 'chräbeli', 'läckerli'],
    'schokolade': ['schoggi', 'schokolade', 'branches', 'schoggistängeli'],
    'senf': ['mayonnaise', 'mayo', 'senf', 'thomy'],
    'tomatensosse': ['tomatensauce', 'tomatenpüree', 'pelati'],
    'nudeln': ['teigwaren', 'hörnli', 'hoernli', 'spätzli', 'spaetzli', 'älplermagronen', 'magronen', 'nudeln', 'pasta'],
    'pfeffer': ['gewürzsalz', 'bouillon', 'streuwürze'],
    'butter': ['vorzugsbutter', 'kochbutter', 'margarine'],
    'milch': ['vollmilch', 'drink', 'milchdrink', 'past', 'uht'],
    'joghurt': ['jogurt', 'jogurt nature', 'birchermüesli-jogurt'],
    'katzenfutter': ['katzenfutter', 'katzenstreu'],
    'tiefkuehl': ['pommes frites', 'fischstäbli', 'tiefgekühlt'],
}

# Schweizer Katalog: Vorschläge beim Tippen (Anzeigename, Bild)
CATALOG = [
    # Früchte
    ('Äpfel', 'apfel'), ('Bananen', 'banane'), ('Birnen', 'birne'), ('Orangen', 'orange'), ('Mandarinen', 'orange'),
    ('Zitronen', 'zitrone'), ('Trauben', 'trauben'), ('Erdbeeren', 'erdbeere'), ('Kirschen', 'kirschen'), ('Zwetschgen', 'zwetschgen'), ('Heidelbeeren', 'heidelbeeren'), ('Himbeeren', 'himbeeren'), ('Mango', 'mango'),
    ('Aprikosen', 'pfirsich'), ('Pfirsiche', 'pfirsich'), ('Ananas', 'ananas'), ('Wassermelone', 'melone'),
    ('Kiwi', 'kiwi'), ('Avocado', 'avocado'),
    # Gemüse
    ('Tomaten', 'tomate'), ('Cherrytomaten', 'tomate'), ('Gurke', 'gurke'), ('Zucchetti', 'zucchetti'), ('Aubergine', 'aubergine'), ('Kürbis', 'kuerbis'), ('Spargel', 'spargel'),
    ('Rüebli', 'karotte'), ('Kartoffeln', 'kartoffel'), ('Zwiebeln', 'zwiebel'), ('Knoblauch', 'knoblauch'),
    ('Peperoni', 'paprika'), ('Kopfsalat', 'salat'), ('Nüsslisalat', 'nuesslisalat'), ('Spinat', 'salat'),
    ('Broccoli', 'brokkoli'), ('Blumenkohl', 'blumenkohl'), ('Mais', 'mais'), ('Champignons', 'pilze'),
    ('Chili', 'chili'), ('Lauch', 'lauch'), ('Fenchel', 'lauch'), ('Randen', 'randen'), ('Ingwer', 'kartoffel'),
    # Brot & Backwaren
    ('Brot', 'brot'), ('Ruchbrot', 'ruchbrot'), ('Vollkornbrot', 'vollkornbrot'), ('Tessinerbrot', 'tessinerbrot'), ('Zopf', 'zopf'), ('Weggli', 'broetchen'), ('Bürli', 'buerli'),
    ('Gipfeli', 'gipfeli'), ('Laugengipfeli', 'laugengipfeli'), ('Baguette', 'baguette'), ('Toastbrot', 'toast'), ('Laugenbrezel', 'brezel'),
    ('Guetzli', 'kekse'), ('Wähe', 'kuchen'),
    # Milchprodukte & Eier
    ('Milch', 'milch'), ('Halbrahm', 'sahne'), ('Vollrahm', 'sahne'), ('Kaffeerahm', 'kaffeerahm'), ('Hafermilch', 'hafermilch'), ('Butter', 'butter'),
    ('Käse', 'kaese'), ('Gruyère', 'kaese'), ('Emmentaler', 'kaese'), ('Appenzeller', 'kaese'),
    ('Raclettekäse', 'raclette'), ('Vacherin', 'kaeselaib'), ('Tête de Moine', 'kaeselaib'), ('Fondue', 'fondue'), ('Mozzarella', 'mozzarella'), ('Reibkäse', 'reibkaese'), ('Parmesan', 'reibkaese'),
    ('Jogurt', 'joghurt'), ('Quark', 'quark'), ('Hüttenkäse', 'quark'), ('Eier', 'eier'),
    # Fleisch, Fisch & Vegi
    ('Cervelat', 'cervelat'), ('Kalbsbratwurst', 'bratwurst'), ('Wienerli', 'wienerli'), ('Landjäger', 'landjaeger'),
    ('Salami', 'salami'), ('Schinken', 'schinken'), ('Bündnerfleisch', 'schinken'), ('Speck', 'schinken'),
    ('Poulet', 'poulet'), ('Pouletbrust', 'pouletbrust'), ('Pouletschenkel', 'haehnchen'), ('Trutenbrust', 'pouletbrust'),
    ('Rindsteak', 'rindsteak'), ('Entrecôte', 'entrecote'), ('Rindsfilet', 'entrecote'), ('Rindsbraten', 'braten'),
    ('Schweinskotelett', 'kotelett'), ('Schweinsbraten', 'braten'), ('Spareribs', 'spareribs'), ('Kalbfleisch', 'kalbfleisch'),
    ('Kalbsplätzli', 'kalbfleisch'), ('Lamm', 'lamm'), ('Voressen', 'voressen'), ('Gulasch', 'voressen'), ('Siedfleisch', 'voressen'),
    ('Geschnetzeltes', 'geschnetzeltes'), ('Fondue chinoise', 'geschnetzeltes'), ('Plätzli', 'schnitzel'), ('Cordon bleu', 'schnitzel'),
    ('Gehacktes', 'hackfleisch'), ('Hackbällchen', 'hackbaellchen'), ('Burger', 'burger'), ('Speckwürfeli', 'speckwuerfeli'),
    ('Fleischkäse', 'fleischkaese'),
    ('Fisch', 'fisch'), ('Lachs', 'lachs'), ('Räucherlachs', 'lachs'), ('Crevetten', 'crevetten'), ('Tofu', 'tofu'),
    # Vorrat
    ('Teigwaren', 'nudeln'), ('Nudeln', 'nudeln'), ('Pasta', 'nudeln'), ('Spaghetti', 'spaghetti'), ('Tagliatelle', 'spaghetti'), ('Fusilli', 'fusilli'), ('Hörnli', 'hoernli'), ('Älplermagronen', 'hoernli'), ('Penne', 'penne'), ('Farfalle', 'farfalle'), ('Lasagne', 'lasagne'), ('Spätzli', 'spaetzli'), ('Knöpfli', 'spaetzli'), ('Ravioli', 'ravioli'), ('Tortellini', 'ravioli'), ('Gnocchi', 'gnocchi'), ('Reis', 'reis'),
    ('Mehl', 'mehl'), ('Zucker', 'zucker'), ('Salz', 'salz'), ('Pfeffer', 'pfeffer'), ('Bouillon', 'pfeffer'),
    ('Öl', 'oel'), ('Olivenöl', 'olivenoel'), ('Essig', 'essig'), ('Honig', 'honig'), ('Konfitüre', 'marmelade'),
    ('Pesto', 'pesto'), ('Tomatensauce', 'tomatensosse'), ('Pelati', 'tomatensosse'), ('Ketchup', 'ketchup'),
    ('Senf', 'senf'), ('Mayonnaise', 'senf'), ('Müesli', 'muesli'), ('Birchermüesli', 'muesli'),
    ('Cornflakes', 'cornflakes'), ('Haferflocken', 'haferflocken'), ('Kaffee', 'kaffee'), ('Kaffeebohnen', 'kaffeebohnen'), ('Kaffeekapseln', 'kaffeekapseln'), ('Tee', 'tee'),
    ('Kakaopulver', 'kakao'), ('Schoggi', 'schokolade'), ('Chips', 'chips'), ('Nüsse', 'nuesse'),
    # Tiefkühl
    ('Glace', 'eis'), ('Tiefkühlpizza', 'pizza'), ('Pommes Frites', 'tiefkuehl'), ('Fischstäbli', 'tiefkuehl'),
    # Getränke
    ('Mineralwasser', 'wasser'), ('Süssmost', 'saft'), ('Orangensaft', 'saft'), ('Eistee', 'cola'),
    ('Cola', 'cola'), ('Bier', 'bier'), ('Rotwein', 'wein'), ('Weisswein', 'wein'), ('Prosecco', 'sekt'),
    # Haushalt & Drogerie
    ('WC-Papier', 'toilettenpapier'), ('Haushaltpapier', 'kuechenrolle'), ('Taschentücher', 'taschentuecher'),
    ('Abwaschmittel', 'spuelmittel'), ('Schwämme', 'schwamm'), ('Waschmittel', 'waschmittel'),
    ('Abfallsäcke', 'muellbeutel'), ('Gebührensäcke', 'muellbeutel'), ('Zahnpasta', 'zahnpasta'),
    ('Zahnbürste', 'zahnbuerste'), ('Shampoo', 'shampoo'), ('Duschgel', 'duschgel'), ('Seife', 'seife'),
    ('Deo', 'deo'), ('Windeln', 'windeln'), ('Batterien', 'batterien'), ('Katzenfutter', 'katzenfutter'),
    ('Hundefutter', 'hundefutter'), ('Blumen', 'blumen'),
    # Weitere Früchte
    ('Nektarinen', 'pfirsich'), ('Grapefruit', 'orange'), ('Clementinen', 'orange'), ('Limetten', 'zitrone'),
    ('Granatapfel', 'apfel'), ('Feigen', 'zwetschgen'), ('Datteln', 'zwetschgen'), ('Kaki', 'orange'),
    ('Papaya', 'mango'), ('Passionsfrucht', 'zwetschgen'), ('Brombeeren', 'heidelbeeren'),
    ('Johannisbeeren', 'himbeeren'), ('Melone', 'melone'), ('Rhabarber', 'lauch'), ('Quitten', 'birne'),
    ('Dörrfrüchte', 'nuesse'), ('Rosinen', 'nuesse'),
    # Weiteres Gemüse & Kräuter
    ('Eisbergsalat', 'salat'), ('Rucola', 'salat'), ('Cicorino', 'salat'), ('Chicorée', 'salat'), ('Mangold', 'salat'),
    ('Weisskabis', 'kohl'), ('Rotkabis', 'kohl'), ('Kohlrabi', 'kohl'), ('Rosenkohl', 'kohl'), ('Wirz', 'kohl'),
    ('Chinakohl', 'kohl'), ('Federkohl', 'kohl'), ('Sellerie', 'lauch'), ('Stangensellerie', 'lauch'),
    ('Frühlingszwiebeln', 'lauch'), ('Schalotten', 'zwiebel'), ('Rote Zwiebeln', 'zwiebel'), ('Radieschen', 'randen'),
    ('Süsskartoffeln', 'kartoffel'), ('Festkochende Kartoffeln', 'kartoffel'), ('Mehligkochende Kartoffeln', 'kartoffel'),
    ('Pastinaken', 'karotte'), ('Grüne Bohnen', 'huelsen'), ('Erbsen', 'huelsen'), ('Kefen', 'huelsen'),
    ('Peterli', 'kraeuter'), ('Basilikum', 'kraeuter'), ('Schnittlauch', 'kraeuter'), ('Koriander', 'kraeuter'),
    ('Minze', 'kraeuter'), ('Rosmarin', 'kraeuter'), ('Thymian', 'kraeuter'), ('Dill', 'kraeuter'), ('Bärlauch', 'kraeuter'),
    ('Eierschwämmli', 'pilze'), ('Steinpilze', 'pilze'), ('Oliven', 'olivenoel'), ('Essiggurken', 'gurke'),
    ('Cornichons', 'gurke'), ('Sauerkraut', 'kohl'),
    # Brot & Backwaren
    ('Knäckebrot', 'wraps'), ('Wraps', 'wraps'), ('Fladenbrot', 'wraps'), ('Zwieback', 'kekse'), ('Croissant', 'croissant'),
    ('Sandwich', 'broetchen'), ('Silserli', 'brezel'), ('Kuchen', 'kuchen'), ('Linzertorte', 'kuchen'),
    ('Blätterteig', 'teig'), ('Kuchenteig', 'teig'), ('Pizzateig', 'teig'), ('Strudelteig', 'teig'),
    # Milchprodukte & Käse
    ('Vollmilch', 'milch'), ('Drink-Milch', 'milch'), ('Laktosefreie Milch', 'milch'), ('Buttermilch', 'milch'),
    ('Kefir', 'milch'), ('Milchdrink', 'milch'), ('Sojamilch', 'hafermilch'), ('Mandelmilch', 'hafermilch'),
    ('Schlagrahm', 'sahne'), ('Saucenhalbrahm', 'sahne'), ('Sauerrahm', 'sahne'), ('Crème fraîche', 'quark'),
    ('Mascarpone', 'quark'), ('Ricotta', 'quark'), ('Frischkäse', 'quark'), ('Rahmquark', 'quark'), ('Hummus', 'quark'),
    ('Naturjogurt', 'joghurt'), ('Fruchtjogurt', 'joghurt'), ('Skyr', 'joghurt'), ('Griechischer Jogurt', 'joghurt'),
    ('Pudding', 'joghurt'), ('Vanillecreme', 'joghurt'), ('Caramelköpfli', 'joghurt'), ('Margarine', 'butter'),
    ('Kochbutter', 'butter'), ('Feta', 'kaese'), ('Sbrinz', 'reibkaese'), ('Tilsiter', 'kaese'), ('Gorgonzola', 'kaese'),
    ('Brie', 'kaeselaib'), ('Camembert', 'kaeselaib'), ('Halloumi', 'kaese'), ('Schmelzkäse', 'kaese'),
    ('Fonduemischung', 'fondue'), ('Hartkäse', 'kaese'), ('Weichkäse', 'kaeselaib'),
    # Fleisch, Wurst & Fisch
    ('Hinterschinken', 'schinken'), ('Rohschinken', 'schinken'), ('Mostbröckli', 'schinken'), ('Mortadella', 'salami'),
    ('Lyoner', 'wurst'), ('Fleischwurst', 'wurst'), ('Aufschnitt', 'wurst'), ('Saucisson', 'salami'), ('Chorizo', 'salami'),
    ('Merguez', 'bratwurst'), ('Schweinsbratwurst', 'bratwurst'), ('Grillwürste', 'bratwurst'), ('Schweinsfilet', 'entrecote'),
    ('Schweinssteak', 'rindsteak'), ('Schweinsgeschnetzeltes', 'geschnetzeltes'), ('Kalbsgeschnetzeltes', 'geschnetzeltes'),
    ('Rindshackfleisch', 'hackfleisch'), ('Poulet-Geschnetzeltes', 'geschnetzeltes'), ('Pouletflügeli', 'haehnchen'),
    ('Chicken Nuggets', 'schnitzel'), ('Ente', 'poulet'), ('Kaninchen', 'braten'), ('Hirschpfeffer', 'voressen'),
    ('Fleischvögel', 'braten'), ('Thon', 'thon'), ('Forelle', 'fisch'), ('Egli', 'fisch'), ('Zander', 'fisch'),
    ('Kabeljau', 'fisch'), ('Pangasius', 'fisch'), ('Fischfilet', 'fisch'), ('Sardinen', 'konserve'), ('Muscheln', 'crevetten'),
    ('Calamari', 'crevetten'), ('Tempeh', 'tofu'), ('Seitan', 'tofu'), ('Falafel', 'hackbaellchen'), ('Vegi-Burger', 'burger'),
    # Vorrat & Konserven
    ('Basmatireis', 'reis'), ('Jasminreis', 'reis'), ('Risottoreis', 'getreide'), ('Milchreis', 'reis'), ('Couscous', 'getreide'),
    ('Bulgur', 'getreide'), ('Quinoa', 'getreide'), ('Polenta', 'getreide'), ('Griess', 'getreide'), ('Linsen', 'huelsen'),
    ('Kichererbsen', 'konserve'), ('Kidneybohnen', 'konserve'), ('Maiskörner', 'konserve'), ('Kokosmilch', 'konserve'),
    ('Ravioli in der Dose', 'konserve'), ('Konserven', 'konserve'), ('Tomatenpüree', 'pesto'), ('Passata', 'tomatensosse'),
    ('Rösti', 'kartoffel'), ('Kartoffelstock', 'kartoffel'), ('Paniermehl', 'mehl'), ('Maizena', 'mehl'), ('Backpulver', 'mehl'),
    ('Hefe', 'mehl'), ('Vanillezucker', 'zucker'), ('Puderzucker', 'zucker'), ('Rohrzucker', 'zucker'), ('Gelierzucker', 'zucker'),
    ('Gemahlene Mandeln', 'nuesse'), ('Haselnüsse', 'nuesse'), ('Baumnüsse', 'nuesse'), ('Erdnüsse', 'nuesse'),
    ('Studentenfutter', 'nuesse'), ('Schokoladenpulver', 'kakao'), ('Rapsöl', 'oel'), ('Sonnenblumenöl', 'oel'),
    ('Balsamico', 'essig'), ('Apfelessig', 'essig'), ('Sojasauce', 'sauce'), ('Chilisauce', 'sauce'), ('Grillsauce', 'ketchup'),
    ('Bratensauce', 'tomatensosse'), ('Gemüsebouillon', 'pfeffer'), ('Paprika edelsüss', 'pfeffer'), ('Curry', 'pfeffer'),
    ('Zimt', 'pfeffer'), ('Muskat', 'pfeffer'), ('Oregano', 'pfeffer'), ('Kräutersalz', 'salz'), ('Erdnussbutter', 'marmelade'),
    ('Schokoaufstrich', 'marmelade'), ('Ahornsirup', 'honig'), ('Kaffeerahm-Portionen', 'kaffeerahm'),
    # Süsses & Snacks
    ('Gummibärli', 'bonbon'), ('Bonbons', 'bonbon'), ('Kaugummi', 'bonbon'), ('Schoggiriegel', 'schokolade'),
    ('Pralinés', 'schokolade'), ('Biber', 'kekse'), ('Cracker', 'kekse'), ('Salzstängeli', 'brezel'), ('Popcorn', 'chips'),
    ('Nachos', 'chips'), ('Apéro-Gebäck', 'kekse'), ('Glacestängel', 'eis'),
    # Tiefkühl
    ('Tiefkühlgemüse', 'tiefkuehl'), ('Tiefkühlspinat', 'tiefkuehl'), ('Tiefkühlbeeren', 'tiefkuehl'), ('Kroketten', 'tiefkuehl'),
    ('Frühlingsrollen', 'tiefkuehl'), ('Tiefkühl-Lasagne', 'lasagne'),
    # Weitere Getränke
    ('Mineralwasser ohne Kohlensäure', 'wasser'), ('Tonic Water', 'wasser'), ('Apfelschorle', 'saft'), ('Apfelsaft', 'saft'),
    ('Multivitaminsaft', 'saft'), ('Holundersirup', 'sirup'), ('Himbeersirup', 'sirup'), ('Energy Drink', 'cola'),
    ('Ginger Beer', 'cola'), ('Alkoholfreies Bier', 'bier'), ('Rosé', 'wein'), ('Champagner', 'sekt'), ('Most', 'saft'),
    ('Gin', 'schnaps'), ('Rum', 'schnaps'), ('Whisky', 'schnaps'), ('Kirsch', 'schnaps'), ('Grappa', 'schnaps'),
    ('Espresso', 'kaffeebohnen'), ('Pulverkaffee', 'kaffee'), ('Kräutertee', 'tee'), ('Grüntee', 'tee'),
    # Haushalt
    ('Allzweckreiniger', 'reiniger'), ('WC-Reiniger', 'reiniger'), ('Glasreiniger', 'reiniger'), ('Entkalker', 'reiniger'),
    ('Scheuermilch', 'reiniger'), ('Geschirrtabs', 'tabs'), ('Klarspüler', 'tabs'), ('Regeneriersalz', 'tabs'),
    ('Weichspüler', 'waschmittel'), ('Fleckenentferner', 'waschmittel'), ('Alufolie', 'folie'), ('Frischhaltefolie', 'folie'),
    ('Backpapier', 'folie'), ('Gefrierbeutel', 'folie'), ('Servietten', 'taschentuecher'), ('Kaffeefilter', 'taschentuecher'),
    ('Kerzen', 'kerze'), ('Teelichter', 'kerze'), ('Zündhölzer', 'kerze'), ('Grillkohle', 'muellbeutel'), ('Glühbirnen', 'batterien'),
    ('Katzenstreu', 'katzenfutter'), ('Hundeleckerli', 'hundefutter'), ('Vogelfutter', 'nuesse'),
    # Drogerie & Baby
    ('Haarspülung', 'shampoo'), ('Flüssigseife', 'seife'), ('Bodylotion', 'creme'), ('Handcreme', 'creme'),
    ('Sonnencreme', 'creme'), ('Gesichtscreme', 'creme'), ('Rasierschaum', 'deo'), ('Haarspray', 'deo'), ('Rasierklingen', 'drogerie'),
    ('Wattestäbchen', 'drogerie'), ('Wattepads', 'drogerie'), ('Binden', 'drogerie'), ('Tampons', 'drogerie'),
    ('Pflaster', 'drogerie'), ('Zahnseide', 'drogerie'), ('Mundspülung', 'shampoo'), ('Feuchttücher', 'drogerie'),
    ('Babynahrung', 'marmelade'), ('Schoppenmilch', 'milch'),
]


def norm(s):
    import unicodedata
    s = s.lower().replace('ß', 'ss')
    s = unicodedata.normalize('NFD', s)
    return ''.join(c for c in s if unicodedata.category(c) != 'Mn').strip()


def hex_svg(color):
    return color


def hex_android(color, op):
    c = color.lstrip('#')
    a = int(round(op * 255))
    return f'#{a:02X}{c.upper()}'


def to_svg(shapes):
    parts = ['<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 64 64">']
    for s in shapes:
        op = f' opacity="{s["op"]:g}"' if s.get('op', 1) < 1 else ''
        if 'stroke' in s:
            parts.append(f'<path d="{s["d"]}" fill="none" stroke="{s["stroke"]}" stroke-width="{s["sw"]:g}" '
                         f'stroke-linecap="round" stroke-linejoin="round"{op}/>')
        else:
            parts.append(f'<path d="{s["d"]}" fill="{s["fill"]}"{op}/>')
    parts.append('</svg>')
    return ''.join(parts)


def to_vector(shapes):
    out = ['<?xml version="1.0" encoding="utf-8"?>',
           '<!-- Automatisch erzeugt von tools/icons/build.py – nicht von Hand ändern -->',
           '<vector xmlns:android="http://schemas.android.com/apk/res/android"',
           '    android:width="64dp" android:height="64dp"',
           '    android:viewportWidth="64" android:viewportHeight="64">']
    for s in shapes:
        op = s.get('op', 1)
        if 'stroke' in s:
            out.append(f'    <path android:pathData="{s["d"]}" android:strokeColor="{hex_android(s["stroke"], op)}" '
                       f'android:strokeWidth="{s["sw"]:g}" android:strokeLineCap="round" android:strokeLineJoin="round" />')
        else:
            out.append(f'    <path android:pathData="{s["d"]}" android:fillColor="{hex_android(s["fill"], op)}" />')
    out.append('</vector>')
    return '\n'.join(out) + '\n'


def keyword_index():
    """Suchbegriff → Bild. Längere Begriffe zuerst, damit 'olivenöl' vor 'öl' greift."""
    idx = {}
    # Reihenfolge = Priorität: Zusatzbegriffe < Bild-Begriffe (spätere, spezifischere Bilder gewinnen) < Katalognamen
    for key, words in EXTRA_KEYWORDS.items():
        for k in words:
            idx.setdefault(norm(k), key)
    for key, ic in ICONS.items():
        for k in ic['keywords']:
            idx[norm(k)] = key
    for name, key in CATALOG:
        idx[norm(name)] = key
    return sorted(idx.items(), key=lambda kv: -len(kv[0]))


def main():
    for _, key in CATALOG:
        assert key in ICONS, f'Bild fehlt: {key}'

    web_dir = os.path.join(ROOT, 'server', 'public', 'icons')
    drawable = os.path.join(ROOT, 'android', 'app', 'src', 'main', 'res', 'drawable')
    os.makedirs(web_dir, exist_ok=True)
    for fn in os.listdir(web_dir):
        if fn.endswith('.svg'):
            os.remove(os.path.join(web_dir, fn))
    for fn in os.listdir(drawable):
        if fn.startswith('item_'):
            os.remove(os.path.join(drawable, fn))

    for key, ic in ICONS.items():
        with open(os.path.join(web_dir, f'{key}.svg'), 'w') as fh:
            fh.write(to_svg(ic['shapes']))
        with open(os.path.join(drawable, f'item_{key}.xml'), 'w') as fh:
            fh.write(to_vector(ic['shapes']))

    index = keyword_index()

    # ---- Website
    js = f"""// Automatisch erzeugt von tools/icons/build.py – nicht von Hand ändern.
// Schweizer Artikelkatalog: Vorschläge beim Tippen und passende Bilder für die Kacheln.
// Die Android-App nutzt dieselben Daten (Catalog.kt).
export const CATALOG = {json.dumps([{'name': n, 'icon': k} for n, k in CATALOG], ensure_ascii=False)};

const KEYWORDS = {json.dumps(index, ensure_ascii=False)};

const norm = (s) => String(s).toLowerCase().replace(/ß/g, 'ss').normalize('NFD').replace(/[\\u0300-\\u036f]/g, '').trim();

/** Name des Bildes (ohne Endung) für einen Artikel oder null */
export function iconFor(name) {{
  const n = norm(name);
  if (!n) return null;
  for (const [k, icon] of KEYWORDS) if (k === n) return icon;
  for (const [k, icon] of KEYWORDS) if (k.length >= 3 && n.includes(k)) return icon;
  return null;
}}

/** HTML für das Kachelbild: SVG aus /icons, sonst ein Einkaufswagen-Emoji */
export function iconHtml(name) {{
  const icon = iconFor(name);
  return icon ? `<img class="icon" src="/icons/${{icon}}.svg" alt="" draggable="false">` : '<span class="emoji">🛒</span>';
}}
"""
    with open(os.path.join(ROOT, 'server', 'public', 'catalog.js'), 'w') as fh:
        fh.write(js)

    # ---- Android
    kt_items = ',\n'.join(f'        "{n}" to "{k}"' for n, k in CATALOG)
    kt_kw = ',\n'.join(f'        "{k}" to "{v}"' for k, v in index)
    kt_res = '\n'.join(f'        "{k}" -> R.drawable.item_{k}' for k in ICONS)
    kt = f"""// Automatisch erzeugt von tools/icons/build.py – nicht von Hand ändern.
package de.einkaufszettel.app

import java.text.Normalizer

/** Schweizer Artikelkatalog (gleiche Daten wie server/public/catalog.js). */
object Catalog {{
    /** Anzeigename to Bild */
    val items: List<Pair<String, String>> = listOf(
{kt_items},
    )

    /** Suchbegriff to Bild, längste Begriffe zuerst */
    private val keywords: List<Pair<String, String>> = listOf(
{kt_kw},
    )

    private fun norm(s: String): String =
        Normalizer.normalize(s.lowercase().replace("ß", "ss"), Normalizer.Form.NFD)
            .replace(Regex("\\\\p{{Mn}}+"), "").trim()

    fun iconFor(name: String): String? {{
        val n = norm(name)
        if (n.isEmpty()) return null
        keywords.firstOrNull {{ it.first == n }}?.let {{ return it.second }}
        return keywords.firstOrNull {{ it.first.length >= 3 && n.contains(it.first) }}?.second
    }}

    /** Drawable für einen Artikel oder null (dann wird ein Emoji gezeigt) */
    fun iconRes(name: String): Int? = when (iconFor(name)) {{
{kt_res}
        else -> null
    }}

    fun suggestions(query: String, extra: List<String>, exclude: Set<String>, limit: Int = 8): List<String> {{
        val q = norm(query)
        if (q.isEmpty()) return emptyList()
        return (extra + items.map {{ it.first }})
            .distinctBy {{ it.lowercase() }}
            .filter {{ norm(it).contains(q) && it.lowercase() !in exclude }}
            .take(limit)
    }}
}}
"""
    with open(os.path.join(ROOT, 'android', 'app', 'src', 'main', 'java', 'de', 'einkaufszettel', 'app', 'Catalog.kt'), 'w') as fh:
        fh.write(kt)
    print(f'{len(ICONS)} Bilder, {len(CATALOG)} Katalogeinträge, {len(index)} Suchbegriffe erzeugt.')


if __name__ == '__main__':
    main()
