"""Fiche Google Play de Lumen TV (format fastlane supply) dans les 8 langues de l'app.

Les noms d'écrans cités ({qs}, {about}…) sont lus dans strings.xml pour rester identiques à l'app.
Usage : python3 gen_listing.py <racine du dépôt>
"""
import os
import re
import sys

ROOT = sys.argv[1]
RES = os.path.join(ROOT, 'app/src/main/res')
LOCALES = {'en-US': 'values', 'fr-FR': 'values-fr', 'nl-NL': 'values-nl', 'ru-RU': 'values-ru',
           'es-ES': 'values-es', 'it-IT': 'values-it', 'tr-TR': 'values-tr', 'ar': 'values-ar'}
KEYS = {'qs': 'quick_settings', 'about': 'about_title', 'done': 'timer_done_title', 'revoke': 'disclosure_a11y_revoke',
        'default': 'scenario_default', 'zen': 'scenario_zen', 'cinema': 'scenario_cinema',
        'mosaic': 'scenario_mosaic', 'desk': 'scenario_desk'}
PRIVACY = 'https://github.com/Momo-ELb/lumen-tv/blob/main/PRIVACY.md'
SOURCE = 'https://github.com/Momo-ELb/lumen-tv'


def strings(folder):
    text = open(os.path.join(RES, folder, 'strings.xml'), encoding='utf-8').read()
    found = {}
    for key, name in KEYS.items():
        m = re.search(r'<string name="%s"[^>]*>(.*?)</string>' % name, text, re.S)
        found[key] = m.group(1).replace("\\'", "'").replace('\\"', '"')
    return found


L = {}

L['en-US'] = dict(
    title='Lumen TV – TV launcher',
    short='A clean Android TV home screen: HDMI tiles, widgets, wallpapers, kids mode',
    full='''Lumen TV is a clean, fast home screen for Android TV, made to be read from the sofa.

YOUR SOURCES FIRST
• One large tile per HDMI input, with a name, a colour and your own picture
• Buttons 1 to 4 on the remote jump straight to HDMI 1 to 4

A HOME SCREEN YOUR WAY
• Rows of apps, folders, a Dock and widgets
• Five layouts: {default}, {zen}, {cinema}, {mosaic}, {desk}
• Themes, focus effects, fonts, icon packs and saved looks
• Continue watching, app channels and a now-playing mini player
• Search across apps, inputs, settings and content

WALLPAPERS AND SCREENSAVER
• A selection of photos, plus Pexels photos and videos with your own free Pexels API key
• Photos and videos sent from your phone with a QR code: no account, everything stays on your home network
• Rotating album from the TV, Immich or WebDAV, and an Art mode with frames and mats
• Screensaver with a clock and animated weather

WIDGETS AND SMART HOME
• Clock, weather for 3 cities, calendar (ICS), news (RSS / Atom), exchange rates, network, guest Wi-Fi QR code
• Home Assistant by room, webhooks, ambient lighting (WLED, Hyperion)

FAMILY
• Kids mode with a parental PIN, PIN lock per app or per input
• Kids timer that ends on a "{done}" screen

REMOTE BUTTONS
• Give a button a new short or long press: Home → Lumen TV, HDMI n, next input, open an app…

ACCESSIBILITY SERVICE
The remote button remapper and the kids timer lock use the Android accessibility service for one thing only: receiving button presses before other apps. Lumen TV explains this and asks for your consent first. It does not read the screen, text or app content, and sends nothing outside the TV. {revoke}

No ads, no account. Crash reports (Firebase Crashlytics) can be turned off in {qs} → {about}.
Privacy policy: {privacy}
Source code: {source}''',
    changelog='First Google Play version: 8 languages (English, French, Dutch, Russian, Spanish, Italian, Turkish, Arabic), consent screens for the accessibility service and notification access, "{about}" screen with the privacy policy and a switch for crash reports.')

L['fr-FR'] = dict(
    title='Lumen TV – launcher TV',
    short='Un accueil Android TV épuré : tuiles HDMI, widgets, fonds d\'écran, mode enfants',
    full='''Lumen TV est un écran d'accueil épuré et rapide pour Android TV, pensé pour être lu depuis le canapé.

VOS SOURCES D'ABORD
• Une grande tuile par entrée HDMI, avec un nom, une couleur et votre propre image
• Les touches 1 à 4 de la télécommande ouvrent directement HDMI 1 à 4

UN ACCUEIL À VOTRE IDÉE
• Rangées d'apps, dossiers, Dock et widgets
• Cinq mises en page : {default}, {zen}, {cinema}, {mosaic}, {desk}
• Thèmes, effets de focus, polices, packs d'icônes et looks enregistrés
• Reprendre, rangées de contenu des apps et mini-lecteur de la lecture en cours
• Recherche dans les apps, les entrées, les réglages et les contenus

FONDS D'ÉCRAN ET ÉCRAN DE VEILLE
• Une sélection de photos, et les photos et vidéos Pexels avec votre propre clé API Pexels gratuite
• Photos et vidéos envoyées depuis votre téléphone avec un QR code : sans compte, tout reste sur votre réseau
• Album tournant depuis la TV, Immich ou WebDAV, et mode Art avec cadres et passe-partout
• Écran de veille avec horloge et météo animée

WIDGETS ET MAISON CONNECTÉE
• Horloge, météo de 3 villes, agenda (ICS), actualités (RSS / Atom), taux de change, réseau, QR code du Wi-Fi invités
• Home Assistant par pièce, webhooks, éclairage d'ambiance (WLED, Hyperion)

FAMILLE
• Mode enfants avec code parental, verrou par app ou par entrée
• Minuteur enfant qui se termine sur un écran « {done} »

TOUCHES DE LA TÉLÉCOMMANDE
• Donnez à une touche un nouvel appui court ou long : Home → Lumen TV, HDMI n, entrée suivante, ouvrir une app…

SERVICE D'ACCESSIBILITÉ
Le remappeur de touches et le verrou du minuteur enfant utilisent le service d'accessibilité d'Android pour une seule chose : recevoir les appuis sur la télécommande avant les autres apps. Lumen TV l'explique et demande votre accord d'abord. Il ne lit ni l'écran, ni le texte, ni le contenu des apps, et n'envoie rien hors de la TV. {revoke}

Sans publicité, sans compte. Les rapports de plantage (Firebase Crashlytics) se coupent dans {qs} → {about}.
Politique de confidentialité : {privacy}
Code source : {source}''',
    changelog='Première version sur Google Play : 8 langues (anglais, français, néerlandais, russe, espagnol, italien, turc, arabe), écrans d\'accord pour le service d\'accessibilité et l\'accès aux notifications, écran « {about} » avec la politique de confidentialité et un interrupteur pour les rapports de plantage.')

L['nl-NL'] = dict(
    title='Lumen TV – tv-launcher',
    short='Strak Android TV-startscherm: HDMI-tegels, widgets, achtergronden, kindermodus',
    full='''Lumen TV is een strak en snel startscherm voor Android TV, gemaakt om vanuit de zetel te lezen.

EERST JE BRONNEN
• Eén grote tegel per HDMI-ingang, met een naam, een kleur en je eigen afbeelding
• Toetsen 1 tot 4 op de afstandsbediening openen meteen HDMI 1 tot 4

EEN STARTSCHERM NAAR JOUW SMAAK
• Rijen apps, mappen, een Dock en widgets
• Vijf indelingen: {default}, {zen}, {cinema}, {mosaic}, {desk}
• Thema's, focuseffecten, lettertypen, icoonpakketten en bewaarde looks
• Verder kijken, kanalen van apps en een minispeler voor wat er nu speelt
• Zoeken in apps, ingangen, instellingen en inhoud

ACHTERGRONDEN EN SCHERMBEVEILIGING
• Een selectie foto's, plus foto's en video's van Pexels met je eigen gratis Pexels-API-sleutel
• Foto's en video's van je telefoon via een QR-code: geen account, alles blijft op je thuisnetwerk
• Wisselend album van de tv, Immich of WebDAV, en een Kunstmodus met lijsten en passe-partouts
• Schermbeveiliging met klok en geanimeerd weer

WIDGETS EN SLIM HUIS
• Klok, weer van 3 steden, agenda (ICS), nieuws (RSS / Atom), wisselkoersen, netwerk, QR-code voor gasten-wifi
• Home Assistant per kamer, webhooks, sfeerverlichting (WLED, Hyperion)

GEZIN
• Kindermodus met ouderlijke pincode, pincodeslot per app of per ingang
• Kindertimer die eindigt op een scherm "{done}"

TOETSEN VAN DE AFSTANDSBEDIENING
• Geef een toets een nieuwe korte of lange druk: Home → Lumen TV, HDMI n, volgende ingang, een app openen…

TOEGANKELIJKHEIDSSERVICE
De toetsenmapper en het slot van de kindertimer gebruiken de toegankelijkheidsservice van Android voor één ding: toetsdrukken van de afstandsbediening ontvangen vóór andere apps. Lumen TV legt dit uit en vraagt eerst je toestemming. Het leest het scherm, tekst en inhoud van apps niet en stuurt niets buiten de tv. {revoke}

Geen advertenties, geen account. Crashrapporten (Firebase Crashlytics) zet je uit in {qs} → {about}.
Privacybeleid: {privacy}
Broncode: {source}''',
    changelog='Eerste versie op Google Play: 8 talen (Engels, Frans, Nederlands, Russisch, Spaans, Italiaans, Turks, Arabisch), toestemmingsschermen voor de toegankelijkheidsservice en de toegang tot meldingen, scherm "{about}" met het privacybeleid en een schakelaar voor crashrapporten.')

L['ru-RU'] = dict(
    title='Lumen TV – лаунчер для ТВ',
    short='Простой главный экран Android TV: плитки HDMI, виджеты, обои, детский режим',
    full='''Lumen TV — простой и быстрый главный экран для Android TV, который удобно читать с дивана.

СНАЧАЛА ВАШИ ИСТОЧНИКИ
• Большая плитка для каждого входа HDMI: название, цвет и ваше собственное изображение
• Кнопки 1–4 на пульте сразу открывают HDMI 1–4

ГЛАВНЫЙ ЭКРАН ПО ВАШЕМУ ВКУСУ
• Ряды приложений, папки, Dock и виджеты
• Пять макетов: {default}, {zen}, {cinema}, {mosaic}, {desk}
• Темы, эффекты фокуса, шрифты, наборы значков и сохранённые стили
• «Продолжить просмотр», каналы приложений и мини-плеер того, что сейчас играет
• Поиск по приложениям, входам, настройкам и контенту

ОБОИ И ЗАСТАВКА
• Подборка фотографий, а также фото и видео Pexels с вашим бесплатным ключом API Pexels
• Фото и видео с телефона по QR-коду: без аккаунта, всё остаётся в вашей домашней сети
• Сменяющийся альбом с ТВ, Immich или WebDAV и режим «Арт» с рамками и паспарту
• Заставка с часами и анимированной погодой

ВИДЖЕТЫ И УМНЫЙ ДОМ
• Часы, погода в 3 городах, календарь (ICS), новости (RSS / Atom), курсы валют, сеть, QR-код гостевого Wi-Fi
• Home Assistant по комнатам, вебхуки, фоновая подсветка (WLED, Hyperion)

СЕМЬЯ
• Детский режим с родительским PIN-кодом, блокировка PIN-кодом для приложения или входа
• Детский таймер, который заканчивается экраном «{done}»

КНОПКИ ПУЛЬТА
• Назначьте кнопке новое короткое или долгое нажатие: Home → Lumen TV, HDMI n, следующий вход, открыть приложение…

СЕРВИС СПЕЦИАЛЬНЫХ ВОЗМОЖНОСТЕЙ
Переназначение кнопок и блокировка детского таймера используют сервис специальных возможностей Android только для одного: получать нажатия кнопок пульта раньше других приложений. Lumen TV объясняет это и сначала спрашивает ваше согласие. Он не читает экран, текст и содержимое приложений и ничего не отправляет за пределы ТВ. {revoke}

Без рекламы и без аккаунта. Отчёты о сбоях (Firebase Crashlytics) отключаются в разделе {qs} → {about}.
Политика конфиденциальности: {privacy}
Исходный код: {source}''',
    changelog='Первая версия в Google Play: 8 языков (английский, французский, нидерландский, русский, испанский, итальянский, турецкий, арабский), экраны согласия для сервиса специальных возможностей и доступа к уведомлениям, экран «{about}» с политикой конфиденциальности и переключателем отчётов о сбоях.')

L['es-ES'] = dict(
    title='Lumen TV – launcher para TV',
    short='Una pantalla de inicio limpia para Android TV: HDMI, widgets, fondos, modo niños',
    full='''Lumen TV es una pantalla de inicio limpia y rápida para Android TV, pensada para leerse desde el sofá.

PRIMERO TUS FUENTES
• Un mosaico grande por cada entrada HDMI, con nombre, color y tu propia imagen
• Los botones 1 a 4 del mando abren directamente HDMI 1 a 4

UNA PANTALLA DE INICIO A TU MANERA
• Filas de apps, carpetas, un Dock y widgets
• Cinco diseños: {default}, {zen}, {cinema}, {mosaic}, {desk}
• Temas, efectos de foco, fuentes, packs de iconos y estilos guardados
• Seguir viendo, canales de las apps y un minirreproductor de lo que suena
• Búsqueda en apps, entradas, ajustes y contenidos

FONDOS Y SALVAPANTALLAS
• Una selección de fotos, y fotos y vídeos de Pexels con tu propia clave API de Pexels gratuita
• Fotos y vídeos enviados desde tu móvil con un código QR: sin cuenta, todo se queda en tu red doméstica
• Álbum rotativo desde la TV, Immich o WebDAV, y modo Arte con marcos y paspartús
• Salvapantallas con reloj y tiempo animado

WIDGETS Y HOGAR CONECTADO
• Reloj, tiempo de 3 ciudades, calendario (ICS), noticias (RSS / Atom), tipos de cambio, red, código QR del wifi de invitados
• Home Assistant por habitación, webhooks, iluminación ambiental (WLED, Hyperion)

FAMILIA
• Modo niños con PIN parental, bloqueo con PIN por app o por entrada
• Temporizador infantil que termina con una pantalla «{done}»

BOTONES DEL MANDO
• Da a un botón una nueva pulsación corta o larga: Home → Lumen TV, HDMI n, entrada siguiente, abrir una app…

SERVICIO DE ACCESIBILIDAD
El reasignador de botones y el bloqueo del temporizador infantil usan el servicio de accesibilidad de Android para una sola cosa: recibir las pulsaciones del mando antes que otras apps. Lumen TV lo explica y pide tu consentimiento primero. No lee la pantalla, el texto ni el contenido de las apps, y no envía nada fuera de la TV. {revoke}

Sin anuncios, sin cuenta. Los informes de fallos (Firebase Crashlytics) se desactivan en {qs} → {about}.
Política de privacidad: {privacy}
Código fuente: {source}''',
    changelog='Primera versión en Google Play: 8 idiomas (inglés, francés, neerlandés, ruso, español, italiano, turco, árabe), pantallas de consentimiento para el servicio de accesibilidad y el acceso a las notificaciones, pantalla «{about}» con la política de privacidad y un interruptor para los informes de fallos.')

L['it-IT'] = dict(
    title='Lumen TV – launcher per TV',
    short='Una schermata Home pulita per Android TV: HDMI, widget, sfondi, modalità bambini',
    full='''Lumen TV è una schermata Home pulita e veloce per Android TV, pensata per essere letta dal divano.

PRIMA LE TUE SORGENTI
• Un riquadro grande per ogni ingresso HDMI, con nome, colore e la tua immagine
• I tasti da 1 a 4 del telecomando aprono subito HDMI da 1 a 4

UNA HOME COME VUOI TU
• File di app, cartelle, un Dock e widget
• Cinque layout: {default}, {zen}, {cinema}, {mosaic}, {desk}
• Temi, effetti di focus, font, pacchetti di icone e look salvati
• Continua a guardare, canali delle app e un mini lettore di ciò che è in riproduzione
• Ricerca tra app, ingressi, impostazioni e contenuti

SFONDI E SALVASCHERMO
• Una selezione di foto, più foto e video Pexels con la tua chiave API Pexels gratuita
• Foto e video inviati dal telefono con un codice QR: nessun account, tutto resta sulla tua rete di casa
• Album a rotazione dalla TV, Immich o WebDAV, e modalità Arte con cornici e passe-partout
• Salvaschermo con orologio e meteo animato

WIDGET E CASA INTELLIGENTE
• Orologio, meteo di 3 città, calendario (ICS), notizie (RSS / Atom), tassi di cambio, rete, codice QR del Wi-Fi ospiti
• Home Assistant per stanza, webhook, illuminazione d'ambiente (WLED, Hyperion)

FAMIGLIA
• Modalità bambini con PIN parentale, blocco con PIN per app o per ingresso
• Timer per bambini che termina con una schermata «{done}»

TASTI DEL TELECOMANDO
• Assegna a un tasto una nuova pressione breve o lunga: Home → Lumen TV, HDMI n, ingresso successivo, aprire un'app…

SERVIZIO DI ACCESSIBILITÀ
La rimappatura dei tasti e il blocco del timer per bambini usano il servizio di accessibilità di Android per una sola cosa: ricevere le pressioni dei tasti del telecomando prima delle altre app. Lumen TV lo spiega e chiede prima il tuo consenso. Non legge lo schermo, il testo o il contenuto delle app e non invia nulla fuori dalla TV. {revoke}

Niente pubblicità, niente account. I rapporti sugli arresti anomali (Firebase Crashlytics) si disattivano in {qs} → {about}.
Informativa sulla privacy: {privacy}
Codice sorgente: {source}''',
    changelog='Prima versione su Google Play: 8 lingue (inglese, francese, olandese, russo, spagnolo, italiano, turco, arabo), schermate di consenso per il servizio di accessibilità e l\'accesso alle notifiche, schermata «{about}» con l\'informativa sulla privacy e un interruttore per i rapporti sugli arresti anomali.')

L['tr-TR'] = dict(
    title='Lumen TV – TV başlatıcısı',
    short='Sade bir Android TV ana ekranı: HDMI kutucukları, widget\'lar, duvar kâğıtları',
    full='''Lumen TV, Android TV için sade ve hızlı bir ana ekrandır; koltuktan rahatça okunacak şekilde tasarlandı.

ÖNCE KAYNAKLARINIZ
• Her HDMI girişi için bir ad, bir renk ve kendi resminizle büyük bir kutucuk
• Kumandadaki 1–4 tuşları doğrudan HDMI 1–4'ü açar

İSTEDİĞİNİZ GİBİ BİR ANA EKRAN
• Uygulama sıraları, klasörler, Dock ve widget'lar
• Beş düzen: {default}, {zen}, {cinema}, {mosaic}, {desk}
• Temalar, odak efektleri, yazı tipleri, simge paketleri ve kaydedilmiş görünümler
• İzlemeye devam et, uygulama kanalları ve çalan içerik için mini oynatıcı
• Uygulamalarda, girişlerde, ayarlarda ve içeriklerde arama

DUVAR KÂĞITLARI VE EKRAN KORUYUCU
• Bir fotoğraf seçkisi, ayrıca ücretsiz Pexels API anahtarınızla Pexels fotoğrafları ve videoları
• Telefonunuzdan QR kodla gönderilen fotoğraflar ve videolar: hesap yok, her şey ev ağınızda kalır
• TV'den, Immich'ten veya WebDAV'dan dönen albüm; çerçeve ve paspartulu Sanat modu
• Saat ve hareketli hava durumu içeren ekran koruyucu

WIDGET'LAR VE AKILLI EV
• Saat, 3 şehrin hava durumu, takvim (ICS), haberler (RSS / Atom), döviz kurları, ağ, misafir Wi-Fi QR kodu
• Odalara göre Home Assistant, webhook'lar, ortam aydınlatması (WLED, Hyperion)

AİLE
• Ebeveyn PIN'li çocuk modu, uygulama veya giriş başına PIN kilidi
• "{done}" ekranıyla biten çocuk zamanlayıcısı

KUMANDA TUŞLARI
• Bir tuşa yeni bir kısa veya uzun basış atayın: Home → Lumen TV, HDMI n, sonraki giriş, bir uygulama aç…

ERİŞİLEBİLİRLİK HİZMETİ
Tuş yeniden atama ve çocuk zamanlayıcısı kilidi, Android erişilebilirlik hizmetini tek bir iş için kullanır: kumanda tuşlarına basışları diğer uygulamalardan önce almak. Lumen TV bunu açıklar ve önce onayınızı ister. Ekranı, metni veya uygulama içeriğini okumaz ve TV'nin dışına hiçbir şey göndermez. {revoke}

Reklam yok, hesap yok. Çökme raporları (Firebase Crashlytics) {qs} → {about} bölümünden kapatılabilir.
Gizlilik politikası: {privacy}
Kaynak kodu: {source}''',
    changelog='Google Play\'deki ilk sürüm: 8 dil (İngilizce, Fransızca, Felemenkçe, Rusça, İspanyolca, İtalyanca, Türkçe, Arapça), erişilebilirlik hizmeti ve bildirim erişimi için onay ekranları, gizlilik politikası ve çökme raporları anahtarıyla "{about}" ekranı.')

L['ar'] = dict(
    title='Lumen TV – واجهة تلفاز',
    short='شاشة رئيسية بسيطة لـ Android TV: مربعات HDMI وأدوات وخلفيات ووضع الأطفال',
    full='''Lumen TV شاشة رئيسية بسيطة وسريعة لـ Android TV، مصممة لتُقرأ بسهولة من الأريكة.

مصادرك أولاً
• مربع كبير لكل مدخل HDMI، باسم ولون وصورتك الخاصة
• الأزرار من 1 إلى 4 في جهاز التحكم تفتح مباشرة HDMI من 1 إلى 4

شاشة رئيسية كما تريد
• صفوف تطبيقات ومجلدات وDock وأدوات
• خمسة تخطيطات: {default}، {zen}، {cinema}، {mosaic}، {desk}
• سمات وتأثيرات تركيز وخطوط وحزم أيقونات ومظاهر محفوظة
• متابعة المشاهدة وقنوات التطبيقات ومشغّل مصغّر لما يُعرض الآن
• بحث في التطبيقات والمداخل والإعدادات والمحتوى

الخلفيات وشاشة التوقف
• مجموعة صور مختارة، وصور ومقاطع Pexels بمفتاح Pexels API المجاني الخاص بك
• صور ومقاطع تُرسل من هاتفك برمز QR: بلا حساب، ويبقى كل شيء على شبكتك المنزلية
• ألبوم متجدد من التلفاز أو Immich أو WebDAV، ووضع فني بإطارات وحواشٍ
• شاشة توقف بساعة وطقس متحرك

الأدوات والمنزل الذكي
• ساعة، وطقس 3 مدن، وتقويم (ICS)، وأخبار (RSS / Atom)، وأسعار صرف، وشبكة، ورمز QR لشبكة Wi-Fi الضيوف
• Home Assistant حسب الغرفة، وWebhooks، وإضاءة محيطية (WLED وHyperion)

العائلة
• وضع الأطفال برمز PIN أبوي، وقفل برمز PIN لكل تطبيق أو مدخل
• مؤقت الأطفال الذي ينتهي بشاشة «{done}»

أزرار جهاز التحكم
• امنح أي زر ضغطة قصيرة أو طويلة جديدة: Home ← Lumen TV، أو HDMI n، أو المدخل التالي، أو فتح تطبيق…

خدمة إمكانية الوصول
تستخدم إعادة تعيين الأزرار وقفل مؤقت الأطفال خدمة إمكانية الوصول في Android لأمر واحد فقط: تلقي ضغطات أزرار جهاز التحكم قبل التطبيقات الأخرى. يشرح Lumen TV ذلك ويطلب موافقتك أولاً. لا يقرأ الشاشة ولا النصوص ولا محتوى التطبيقات، ولا يرسل شيئاً خارج التلفاز. {revoke}

بلا إعلانات وبلا حساب. يمكن إيقاف تقارير الأعطال (Firebase Crashlytics) من {qs} ← {about}.
سياسة الخصوصية: {privacy}
الشيفرة المصدرية: {source}''',
    changelog='أول إصدار على Google Play: 8 لغات (الإنجليزية والفرنسية والهولندية والروسية والإسبانية والإيطالية والتركية والعربية)، وشاشات موافقة لخدمة إمكانية الوصول والوصول إلى الإشعارات، وشاشة «{about}» مع سياسة الخصوصية ومفتاح لتقارير الأعطال.')

LIMITS = {'title': 30, 'short': 80, 'full': 4000, 'changelog': 500}
FILES = {'title': 'title.txt', 'short': 'short_description.txt', 'full': 'full_description.txt',
         'changelog': 'changelogs/13.txt'}

problems = []
for locale, folder in LOCALES.items():
    names = strings(folder)
    names.update(privacy=PRIVACY, source=SOURCE)
    base = os.path.join(ROOT, 'fastlane/metadata/android', locale)
    for field, name in FILES.items():
        text = L[locale][field].format(**names).strip() + '\n'
        if len(text.strip()) > LIMITS[field]:
            problems.append('%s %s : %d > %d' % (locale, field, len(text.strip()), LIMITS[field]))
        path = os.path.join(base, name)
        os.makedirs(os.path.dirname(path), exist_ok=True)
        open(path, 'w', encoding='utf-8').write(text)
    print(locale, {f: len(L[locale][f].format(**names).strip()) for f in FILES})
if problems:
    sys.exit('\n'.join(problems))
