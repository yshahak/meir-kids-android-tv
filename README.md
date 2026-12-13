# ערוץ מאיר לטלוויזיה · Meir Kids TV (unofficial)

אפליקציית Android TV פשוטה, נקייה וידידותית לילדים עבור **מנויים משלמים** של ערוץ מאיר לילדים.
A clean, kid-friendly Android TV client for **paying subscribers** of Meir Kids (meirkids.co.il).

## 📸 צילומי מסך · Screenshots

<table>
  <tr>
    <td width="50%"><img src="docs/screenshots/home.jpg" alt="מסך הבית: המשך צפייה והסדרות המובילות · Home: Continue Watching and Top Series" width="100%"></td>
    <td width="50%"><img src="docs/screenshots/top-series.jpg" alt="הסדרות המובילות עם פוסטרים גדולים · Top Series row with big posters" width="100%"></td>
  </tr>
</table>

## ⚠️ הבהרה

<div dir="rtl">

זהו פרויקט קהילתי לא רשמי, ואינו קשור לערוץ מאיר בשום צורה.

האפליקציה מיועדת למנויים משלמים בלבד. היא אינה עוקפת מנוי, אינה מאחסנת ואינה מפיצה תוכן: היא רק מציגה את הקטלוג הציבורי של האתר ומנגנת את הסרטונים דרך חשבון המנוי שלכם, בדיוק כמו הדפדפן.

</div>

## ⚠️ Disclaimer

This is an unofficial third-party client, **not affiliated with or endorsed by Meir Kids**.

It is intended for paying subscribers only. It does not bypass subscriptions and does not host or redistribute any content. Videos are streamed from the official sources using your own subscriber account, just like the web browser. If you are not a subscriber, please subscribe at [meirkids.co.il](https://meirkids.co.il/).

## מה יש באפליקציה · Features

- 🧸 **ריבועים גדולים וברורים** – מסך בית ויזואלי שמותאם לילדים בני 5 עם שלט: פוסטרים גדולים, מסגרת זהב ברורה סביב הפריט המסומן.
  Big, picture-first tiles designed for a 5-year-old with a TV remote, with an unmistakable focus ring.
- ▶️ **המשך צפייה** – כרטיס אחד לכל סדרה עם פס התקדמות, חוזר בדיוק לאותה נקודה. Continue Watching with resume.
- 📺 שורות **הסדרות המובילות**, **קטנטנים**, **פרשת שבוע** ו**כל הסדרות**.
- 🗂️ **מעבר עונות קל** – כפתורי עונה גדולים; האפליקציה זוכרת את העונה האחרונה. Easy season switching.
- ⏭️ **פרק הבא אוטומטי** עם ספירה לאחור של 5 שניות. Auto-play next episode.
- 📱 **התחברות מהטלפון בסריקת QR** (או הקלדה בשלט). Phone QR login - no typing passwords with a remote.
- 🔄 **קטלוג מתעדכן כל יום** אוטומטית דרך GitHub Actions. Daily catalog sync.
- 🔍 חיפוש בעברית לסדרות ולפרקים.

## התקנה · Installation

### Google TV / Chromecast / Xiaomi TV Box (בלי מחשב)
1. בטלוויזיה: **הגדרות → מערכת → מידע כללי**, ולחצו 7 פעמים על **Android TV OS build** כדי להפעיל מצב מפתח.
2. התקינו מחנות האפליקציות את **Downloader** (של AFTVnews).
3. **הגדרות → אפליקציות → הרשאות → התקנת אפליקציות לא מוכרות**: אשרו ל-Downloader.
4. פתחו את Downloader והקלידו את הקישור לקובץ ה-APK מדף ה-Releases של הפרויקט, ואז אשרו התקנה.
5. פתחו את **ערוץ מאיר**, סרקו את קוד ה-QR עם הטלפון והתחברו עם פרטי המנוי שלכם.

### Using adb
```bash
adb connect <tv-ip>:<port>        # Settings → Developer options → Wireless debugging
adb install -r meirkids-tv-v1.1.apk
```
> Switching between differently-signed builds (e.g. a self-built debug APK and an official release) needs `adb uninstall com.meirkids.tv` first, and that clears watch progress and the login.

## בנייה מהקוד · Build from source

Requirements: JDK 17, Android SDK (platform 34, build-tools 34.0.0).

```bash
./gradlew assembleDebug            # app/build/outputs/apk/debug/app-debug.apk
./gradlew assembleRelease          # minified; signed with your debug key unless a keystore is configured
./gradlew testDebugUnitTest        # catalog parser tests
```

Release signing (optional): create a properties file **outside the repo** with
`storeFile`, `storePassword`, `keyAlias`, `keyPassword` and run with `KEYSTORE_PROPERTIES=/path/to/keystore.properties`.
In CI, set the `KEYSTORE_B64`, `KEYSTORE_PASSWORD` and `KEY_ALIAS` repository secrets.

Remote catalog URL: `-PcatalogUrl=https://raw.githubusercontent.com/yshahak/meir-kids-android-tv/main/catalog/catalog.tsv` (CI sets it automatically).

## הקטלוג · Catalog

`scripts/build_catalog.py` builds `catalog/catalog.tsv` and `catalog/catalog.json` from **public** pages only (no login, no cookies), and copies the TSV into `app/src/main/assets/`.
The app boots from the bundled or cached catalog right away and checks the remote copy in the background (at most every 6 hours, using ETag).

```
T  <topCount>
S  <setId> <slug> <title> <posterUrl> <episodeCount> <tags>
N  <season>            # 0 = no season
E  <idxNumber> <episodeNumber> <title>
```

## פרטיות · Privacy

- The username and password are sent once, directly to the official login endpoint, and are **never stored**. Only the site's session cookie is kept in the app's private storage.
- Phone QR login runs a tiny HTTP server on your home network **only while the login screen is open**.
- No analytics, no tracking, no third-party servers.

## License

MIT - see [LICENSE](LICENSE). All show names, images and videos belong to their respective owners.
