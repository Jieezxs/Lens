package com.example.lens;

import com.google.mlkit.nl.languageid.LanguageIdentification;
import com.google.mlkit.nl.languageid.LanguageIdentifier;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class TranslationManager {

    private final String APPS_SCRIPT_URL =
            "https://script.google.com/macros/s/AKfycbz_MlClD0lPsgMKmYGYq1uuEqOkgitezCHFA9Ax9Emr8JnqmkRzy0__QVKhOGfMbuN8/exec";

    private final String[] sourceLanguageNames = {
            "Detected Language",
            "English",
            "Filipino / Tagalog",
            "Korean"
    };

    private final String[] sourceLanguageCodes = {
            "auto", "en", "tl", "ko"
    };

    private final String[] targetLanguageNames = {
            "English",
            "Filipino / Tagalog",
            "Korean"
    };

    private final String[] targetLanguageCodes = {
            "en", "tl", "ko"
    };

    private final ExecutorService networkExecutor = Executors.newSingleThreadExecutor();
    private final LanguageIdentifier languageIdentifier;

    public interface OnTranslationListener {
        void onSuccess(String translatedText, String detectedSourceLangName, String detectedSourceLangCode);
        void onFailure(Exception e);
    }

    public interface OnLanguageDetectedListener {
        void onDetected(String languageCode, String languageName);
    }

    public TranslationManager() {
        languageIdentifier = LanguageIdentification.getClient();
    }

    public String[] getSourceLanguageNames() { return sourceLanguageNames; }
    public String[] getSourceLanguageCodes() { return sourceLanguageCodes; }
    public String[] getTargetLanguageNames() { return targetLanguageNames; }
    public String[] getTargetLanguageCodes() { return targetLanguageCodes; }

    public void detectLanguage(String text, OnLanguageDetectedListener listener) {
        if (text == null || text.trim().isEmpty()) {
            listener.onDetected("en", "English");
            return;
        }

        if (languageIdentifier != null) {
            languageIdentifier.identifyLanguage(text)
                    .addOnSuccessListener(langCode -> {
                        String code = langCode.toLowerCase();
                        String resolvedCode;
                        if ("en".equals(code)) {
                            resolvedCode = "en";
                        } else if ("tl".equals(code) || "fil".equals(code)) {
                            resolvedCode = "tl";
                        } else if ("ko".equals(code)) {
                            resolvedCode = "ko";
                        } else if ("und".equals(code)) {
                            resolvedCode = detectLanguageCodeInternal(text);
                        } else {
                            resolvedCode = "none";
                        }
                        listener.onDetected(resolvedCode, languageNameFromCode(resolvedCode));
                    })
                    .addOnFailureListener(e -> {
                        String fallbackCode = detectLanguageCodeInternal(text);
                        listener.onDetected(fallbackCode, languageNameFromCode(fallbackCode));
                    });
            return;
        }

        String fallbackCode = detectLanguageCodeInternal(text);
        listener.onDetected(fallbackCode, languageNameFromCode(fallbackCode));
    }

    public void translateText(String textToTranslate, String srcCode, String tgtCode, OnTranslationListener listener) {
        if (textToTranslate == null || textToTranslate.trim().isEmpty()) {
            listener.onFailure(new Exception("Empty text"));
            return;
        }

        networkExecutor.execute(() -> {
            try {
                AppsScriptResult result = callAppsScriptTranslate(textToTranslate, srcCode, tgtCode);
                String resolvedCode = result.detectedSourceLang;
                String resolvedName = languageNameFromCode(resolvedCode);
                listener.onSuccess(result.translatedText, resolvedName, resolvedCode);
            } catch (Exception e1) {
                try {
                    TranslationOutcome outcome = callGoogleTranslate(textToTranslate, srcCode, tgtCode);
                    String resolvedCode = outcome.detectedSourceLang;
                    String resolvedName = languageNameFromCode(resolvedCode);
                    listener.onSuccess(outcome.translatedText, resolvedName, resolvedCode);
                } catch (Exception e2) {
                    listener.onFailure(e2);
                }
            }
        });
    }

    public String detectLanguageCodeInternal(String text) {
        if (text == null || text.trim().isEmpty()) {
            return "";
        }

        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if ((c >= '\uAC00' && c <= '\uD7A3') || (c >= '\u3131' && c <= '\u318E')) {
                return "ko";
            }
        }

        String lowerRaw = text.toLowerCase();

        if (lowerRaw.matches(".*[áéíóúü¿¡çàèìòùâêîôûäöëß].*")) {
            return "";
        }

        String lower = " " + lowerRaw.replaceAll("[^a-z\\s]", " ") + " ";

        String[] tagalogMarkers = {
                " ang ", " ng ", " mga ", " sa ", " ko ", " mo ", " ka ",
                " ako ", " ikaw ", " siya ", " kami ", " tayo ", " sila ",
                " ito ", " iyon ", " dito ", " doon ", " at ", " o ",
                " pero ", " dahil ", " kung ", " kapag ", " para ", " na ",
                " pa ", " ba ", " po ", " ho ", " rin ", " din ", " lang ",
                " lamang ", " may ", " mayroon ", " wala ", " hindi ", " oo ",
                " ano ", " alin ", " saan ", " kailan ", " bakit ", " paano ", " sino ",
                " akin ", " amin ", " atin ", " inyo ", " kanila ", " kaniya ", " niya ",
                " niyo ", " nila ", " namin ", " huwag ", " ayaw ", " gusto ", " dapat ",
                " pwede ", " kaya ", " baka ", " ngayon ", " bukas ", " kahapon ", " mamaya ",
                " salamat ", " kamusta ", " kumusta ", " mabuti ", " maganda ",
                " isa ", " dalawa ", " tatlo ", " apat ", " lima ", " anim ", " pito ", " walo ", " siyam ", " sampu ",
                " tao ", " bata ", " lalaki ", " babae ", " nanay ", " tatay ", " ate ", " kuya ", " pamilya ", " kaibigan ",
                " kain ", " tulog ", " lakad ", " takbo ", " sulat ", " basa ", " aral ", " trabaho ", " tulong ",
                " malaki ", " maliit ", " masaya ", " malungkot ", " mabilis ", " mabagal ", " maayos ", " sobra ", " medyo ",
                " bahay ", " paaralan ", " eskwelahan ", " kalsada ", " lugar ", " itaas ", " ibaba ", " loob ", " labas ",
                " umaga ", " hapon ", " tanghali ", " gabi ", " araw ", " buwan ", " taon ", " linggo ",
                " sana ", " naman ", " talaga ", " siguro ", " madali ", " mahirap ", " lalo ", " kaysa ", " habang ",
                " ngunit ", " subalit ", " sapagkat ", " samantalang ", " bagamat ", " sakaling ", " bago ",
                " pagkatapos ", " noong ", " ngayong ", " kagabi ", " kanina ", " nung ",
                " teka ", " sandali ", " hintay ", " tara ", " dali ", " bilis ", " alis ", " pasok ", " upo ",
                " gising ", " inom ", " ligo ", " bihis ", " laro ", " kwento ", " biro ", " tawa ", " iyak ",
                " galit ", " tuwa ", " takot ", " gulat ", " pagod ", " gutom ", " uhaw ", " sarap ", " init ",
                " lamig ", " ulan ", " hangin ", " ulap ", " bituin ", " dagat ", " bundok ", " ilog ", " puno ",
                " marami ", " kaunti ", " ilan ", " lahat ", " bawat ", " iba ", " pareho ", " magkaiba ", " totoo ", " huwad ", " tama ", " mali ", " sakto ", " kulang ", " sobra ", " libre ", " bayad ", " gising ", " tulog ", " payapa ", " gulo ", " tahimik ", " ingay ", " linis ", " dumi ", " bango ", " baho ", " liwanag ", " dilim ", " sikip ", " luwag ", " lapit ", " layo ", " taas ", " baba ", " loob ", " labas ", " harap ", " likod ", " tabi ", " gitna ", " gilid ", " dulo ", " simula ", " wakas ", " huli ", " una ", " pangalawa ", " pangatlo ", " paborito ", " gusto ", " ayaw ", " galit ", " tuwa ", " takot ", " gulat ", " lungkot ", " saya ", " hiya ", " ganda ", " pangit ", " swerte ", " malas ", " galing ", " husay ", " talino ", " sipag ", " tamad ", " bait ", " sama ", " tapang ", " duwag ", " yaman ", " hirap ", " gutom ", " uhaw ", " pagod ", " lakas ", " hina ", " sigla ", " tamlay ", " bago ", " luma ", " mura ", " mahal ", " sariwa ", " lanta ", " hinog ", " hilaw ", " luto ", " sunog ", " malambot ", " matigas ", " matulis ", " mapurol ", " makapal ", " manipis ", " mabigat ", " magaan ", " malawak ", " makitid ", " malalim ", " mababaw ", " tuwid ", " baliko ", " kurbada ", " bilog ", " parisukat ", " tatsulok ", " parihaba ", " bilohaba ",
                " bulaklak ", " hayop ", " aso ", " pusa ", " ibon ", " isda ", " manok ", " baka ", " baboy ",
                " kambing ", " kabayo ", " leon ", " tigre ", " elepante ", " unggoy ", " ahas ", " hipon ",
                " alimango ", " pusit ", " gulay ", " prutas ", " mangga ", " saging ", " sili ", " sibuyas ",
                " bawang ", " luya ", " kamatis ", " patatas ", " karot ", " repolyo ", " talong ", " okra ",
                " sitaw ", " kangkong ", " mustasa ", " pechay ", " labanos ", " patola ", " kalabasa ", " sayote ",
                " singkamas ", " ubi ", " kamote ", " gabi ", " mais ", " niyog ", " buko ", " tubo ", " kape ",
                " tsaa ", " tubig ", " gatas ", " alak ", " serbesa ", " suka ", " toyo ", " patis ", " bagoong ",
                " pagkain ", " hapag-kainan ", " silid-tulugan ", " banyo ", " kusina ", " salas ", " hagdan ", " bubong ", " pinto ", " bintana ", " sahig ", " dingding ", " bakuran ", " hardin ", " eskwela ", " simbahan ", " palengke ", " tindahan ", " ospital ", " munisipyo ", " barangay ", " kapitan ", " pulis ", " bumbero ", " guro ", " doktor ", " nars ", " sundalo ", " drayber ", " kartero ", " mangingisda ", " magsasaka ", " manggagawa ", " arkitekto ", " inhinyero ", " abogado ", " dentista ", " piloto ", " istudyante ", " kaklase ", " kaibigan ", " kasintahan ", " asawa ", " anak ", " magulang ", " lolo ", " lola ", " tiyo ", " tiya ", " pinsan ", " hipag ", " bayaw ", " pamangkin ",
                " asin ", " paminta ", " asukal ", " mantika ", " mantikilya ", " keso ", " tinapay ", " suman ",
                " bibingka ", " puto ", " kutsinta ", " halohalo ", " sorbetes ", " tsokolate ", " kendi ", " biskwit ",
                " ulam ", " kanin ", " agahan ", " tanghalian ", " hapunan ", " meryenda ",
                " ninyo ", " kanila ", " kanino ", " saanman ", " sinuman ", " anuman ", " alinman ",
                " pawang ", " tanging ", " anupa't ", " samakatuwid ", " alalaong ", " bagkus ", " sakali ",
                " mandin ", " diyan ", " dito ", " doon ", " niyan ", " nito ", " noon ", " ngayong ",
                " pula ", " asul ", " bughaw ", " dilaw ", " berde ", " luntian ", " itim ", " puti ",
                " kulay ", " kayumanggi ", " ube ", " rosas ", " kahel ", " abuhon ", " abo ", " ginto ", " pilak ",
                " maroon ", " lila ", " magenta ", " turkesa ", " tanso ", " bronse ", " matingkad ", " mapusyaw ",
                " fuchsia ", " cream ", " ivory ", " lavender ", " mint ", " peach ", " coral ", " mustard ", " khaki ",
                " usa ", " pawikan ", " buwaya ", " palaka ", " loro ", " maya ", " kalapati ",
                " agila ", " paniki ", " daga ", " pating ", " balyena ", " dikya ", " oso ", " lobo ",
                " tupa ", " pato ", " gansa ",
                " selpon ", " kompyuter ", " telebisyon ", " radyo ", " kotse ", " sasakyan ", " bus ", " eroplano ", " barko ", " bisikleta ", " motorsiklo ", " tren ", " traysikel ", " jeepney ", " jeep ", " lapis ", " papel ", " kwaderno ", " bag ", " sapatos ", " damit ", " pantalon ", " kamiseta ", " medyas ", " sumbrero ", " salamin ", " relo ", " kwintas ", " singsing ", " pulseras ", " hikaw ", " payong ", " abaniko ", " unan ", " kumot ", " kama ", " mesa ", " upuan ", " ilaw ", " bombilya ", " gripo ", " tabo ", " timba ", " sabon ", " shampoo ", " tuwalya ", " toothpaste ", " sipilyo ", " suklay ", " gunting ", " kutsilyo ", " sandok ", " kawali ", " kaldero ", " tasa ", " baso ", " plato ", " kutsara ", " tinidor ", " tray ", " pitsel ", " termos ", " walis ", " dustpan ", " basurahan ", " basahan ", " lababo ", " kasilyas ", " palikuran ",
                " palagi ", " madalas ", " minsan ", " bihirang ", " kailanman ", " dati ", " noon ", " ngayon ", " mamaya ", " bukas ", " kahapon ", " kanina ", " sandali ", " muli ", " ulit ", " pati ", " naman ", " kasi ", " kaya ", " pala ", " daw ", " raw ", " e ", " o ", " eh ", " ah ", " oh ", " ha ", " huwag ", " sige ", " tara ", " dali ", " bilis ", " alis ", " pasok ", " upo ",
                " gising ", " inom ", " ligo ", " bihis ", " laro ", " kwento ", " biro ", " tawa ", " iyak ",
                " galit ", " tuwa ", " takot ", " gulat ", " pagod ", " gutom ", " uhaw ", " sarap ", " init ",
                " lamig ", " ulan ", " hangin ", " ulap ", " bituin ", " dagat ", " bundok ", " ilog ", " puno "
        };

        String[] englishMarkers = {
                " the ", " and ", " is ", " are ", " was ", " were ", " be ", " been ", " being ",
                " this ", " that ", " these ", " those ", " with ", " for ", " from ",
                " you ", " your ", " yours ", " he ", " him ", " his ", " she ", " her ", " hers ",
                " it ", " its ", " we ", " us ", " our ", " ours ", " they ", " them ", " their ",
                " to ", " of ", " in ", " on ", " at ", " by ", " an ", " but ", " or ", " if ",
                " so ", " because ", " about ", " into ", " through ", " before ", " after ",
                " not ", " can ", " will ", " would ", " could ", " should ", " may ", " might ",
                " what ", " where ", " when ", " why ", " how ", " who ", " which ",
                " hello ", " good ", " morning ", " afternoon ", " evening ", " night ",
                " thank ", " thanks ", " please ", " yes ", " no ", " have ", " has ", " had ",
                " do ", " does ", " did ", " make ", " made ", " know ", " take ", " see ",
                " come ", " think ", " look ", " want ", " give ", " use ", " find ", " tell ",
                " ask ", " work ", " seem ", " feel ", " try ", " leave ", " call ", " great ",
                " new ", " old ", " high ", " small ", " large ", " little ", " big ", " right ",
                " wrong ", " early ", " late ", " young ", " important ", " public ", " bad ",
                " same ", " able ", " world ", " life ", " hand ", " part ", " eye ", " woman ",
                " place ", " work ", " week ", " case ", " point ", " government ", " company ",
                " number ", " group ", " problem ", " fact ", " street ", " road ", " house ",
                " building ", " room ", " door ", " window ", " floor ", " wall ", " roof ",
                " kitchen ", " bathroom ", " bedroom ", " garden ", " park ", " school ",
                " college ", " university ", " library ", " hospital ", " clinic ", " doctor ",
                " nurse ", " patient ", " medicine ", " pharmacy ", " store ", " market ",
                " shop ", " mall ", " supermarket ", " restaurant ", " cafe ", " hotel ",
                " bank ", " money ", " cash ", " card ", " coin ", " price ", " cost ",
                " cheap ", " expensive ", " discount ", " sale ", " buy ", " sell ", " pay ",
                " bill ", " receipt ", " tax ", " office ", " boss ", " employee ", " coworker ",
                " meeting ", " project ", " task ", " deadline ", " report ", " email ", " phone ",
                " chat ", " internet ", " wifi ", " computer ", " laptop ", " screen ",
                " keyboard ", " mouse ", " printer ", " camera ", " photo ", " video ",
                " music ", " song ", " movie ", " film ", " show ", " actor ", " actress ",
                " singer ", " dancer ", " artist ", " writer ", " book ", " paper ", " pen ",
                " pencil ", " notebook ", " bag ", " shoe ", " shirt ", " pants ", " dress ",
                " skirt ", " hat ", " coat ", " jacket ", " glove ", " sock ", " watch ",
                " clock ", " ring ", " necklace ", " bracelet ", " glasses ", " sun ", " moon ",
                " star ", " sky ", " cloud ", " rain ", " storm ", " wind ", " snow ", " fire ",
                " earth ", " rock ", " sand ", " tree ", " flower ", " grass ", " leaf ",
                " animal ", " bird ", " fish ", " insect ", " spider ", " snake ", " frog ",
                " turtle ", " monkey ", " bear ", " lion ", " tiger ", " elephant ", " horse ",
                " cow ", " pig ", " sheep ", " goat ", " dog ", " cat ", " mouse ", " rabbit ",
                " chicken ", " duck ", " goose ", " turkey ",
                " everyone ", " everything ", " anywhere ", " someone ", " something ", " somewhere ",
                " anyone ", " anything ", " no one ", " nothing ", " nowhere ", " each ", " every ",
                " both ", " either ", " neither ", " another ", " such ", " without ", " within ",
                " under ", " over ", " above ", " below ", " between ", " among ", " against ",
                " during ", " since ", " until ", " although ", " though ", " whereas ", " unless ",
                " whether ", " therefore ", " however ", " meanwhile ", " furthermore ", " moreover ",
                " instead ", " otherwise ", " accept ", " allow ", " arrive ", " become ", " begin ",
                " believe ", " build ", " carry ", " catch ", " change ", " choose ", " close ",
                " consider ", " continue ", " create ", " decide ", " develop ", " die ", " discover ",
                " discuss ", " draw ", " drink ", " drive ", " eat ", " explain ", " fall ", " fight ",
                " fill ", " follow ", " forget ", " form ", " happen ", " hear ", " hold ", " hope ",
                " include ", " kill ", " lead ", " learn ", " let ", " like ", " live ", " lose ",
                " love ", " meet ", " move ", " need ", " offer ", " pass ", " play ", " pull ",
                " push ", " reach ", " read ", " receive ", " remember ", " run ", " say ", " send ",
                " serve ", " show ", " sit ", " speak ", " spend ", " stand ", " start ", " stay ",
                " stop ", " talk ", " teach ", " throw ", " understand ", " walk ", " watch ",
                " win ", " write ",
                " red ", " blue ", " yellow ", " green ", " black ", " white ", " brown ",
                " purple ", " pink ", " orange ", " grey ", " gray ", " gold ", " silver ",
                " violet ", " maroon ", " navy ", " cyan ", " magenta ", " teal ", " peach ",
                " zebra ", " giraffe ", " kangaroo ", " panda ", " koala ", " hippo ", " rhino ",
                " fox ", " hedgehog ", " squirrel ", " raccoon ", " owl ", " penguin ", " dolphin ",
                " seal ", " walrus ", " octopus ", " lobster ", " butterfly ", " bee ", " ant ",
                " mosquito ", " fly ", " worm ",
                " furthermore ", " moreover ", " consequently ", " therefore ", " meanwhile ", " nonetheless ",
                " nevertheless ", " otherwise ", " instead ", " similarly ", " likewise ", " in addition ",
                " on the other hand ", " in contrast ", " as a result ", " for example ", " such as ",
                " in particular ", " specifically ", " above all ", " after all ", " all of a sudden ",
                " as soon as ", " at least ", " by the way ", " even though ", " first of all ",
                " in fact ", " in general ", " in other words ", " in short ", " on the whole ",
                " so far ", " to begin with ", " to sum up ", " up to now ", " what is more ",
                " according to ", " along with ", " apart from ", " as well as ", " because of ",
                " due to ", " except for ", " instead of ", " owing to ", " rather than ",
                " thanks to ", " with regard to ", " with respect to "
        };

        int tagalogScore = 0;
        for (String marker : tagalogMarkers) {
            if (lower.contains(marker)) {
                tagalogScore++;
            }
        }

        int englishScore = 0;
        for (String marker : englishMarkers) {
            if (lower.contains(marker)) {
                englishScore++;
            }
        }

        String[] words = lower.trim().split("\\s+");
        for (String w : words) {
            if (w.isEmpty()) continue;
            if (w.startsWith("mag") || w.startsWith("nag") || w.startsWith("um")
                    || w.startsWith("pag") || w.startsWith("maka") || w.startsWith("naka")
                    || w.startsWith("paki") || w.startsWith("ipang") || w.startsWith("maki")
                    || w.startsWith("naki") || w.startsWith("magka") || w.startsWith("nagka")) {
                tagalogScore++;
            }
            if (w.length() > 4 && (w.endsWith("tion") || w.endsWith("ing") || w.endsWith("ly"))) {
                englishScore++;
            }
        }

        if (tagalogScore == 0 && englishScore == 0) {
            return "";
        }

        if (tagalogScore > englishScore) {
            return "tl";
        }

        if (englishScore > tagalogScore) {
            return "en";
        }

        return "";
    }

    public String languageNameFromCode(String code) {
        if ("ko".equals(code)) return "Korean";
        if ("tl".equals(code)) return "Filipino / Tagalog";
        if ("en".equals(code)) return "English";
        return "Unknown (Not supported)";
    }

    private AppsScriptResult callAppsScriptTranslate(String text, String sl, String tl) throws Exception {
        HttpURLConnection conn = null;
        try {
            String encodedText = URLEncoder.encode(text, StandardCharsets.UTF_8.name());
            String apiUrl = APPS_SCRIPT_URL + "?text=" + encodedText + "&sl=" + sl + "&tl=" + tl;

            URL url = new URL(apiUrl);
            conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(10000);
            conn.setReadTimeout(10000);

            int responseCode = conn.getResponseCode();
            if (responseCode != HttpURLConnection.HTTP_OK) {
                throw new Exception("HTTP " + responseCode);
            }

            BufferedReader reader = new BufferedReader(
                    new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8)
            );
            StringBuilder responseBuilder = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) {
                responseBuilder.append(line);
            }
            reader.close();

            JSONObject jsonObject = new JSONObject(responseBuilder.toString());
            String translated = jsonObject.optString("translatedText", "");
            String detected = jsonObject.optString("sourceLang", sl);

            if (translated.isEmpty()) {
                throw new Exception("Apps Script returned empty result");
            }

            return new AppsScriptResult(translated, detected);
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
    }

    private TranslationOutcome callGoogleTranslate(String text, String sl, String tl) throws Exception {
        HttpURLConnection conn = null;
        try {
            String encodedText = URLEncoder.encode(text, StandardCharsets.UTF_8.name());
            String apiUrl = "https://translate.googleapis.com/translate_a/single?client=gtx&sl="
                    + sl + "&tl=" + tl + "&dt=t&q=" + encodedText;

            URL url = new URL(apiUrl);
            conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("GET");
            conn.setRequestProperty("User-Agent", "Mozilla/5.0");
            conn.setConnectTimeout(8000);
            conn.setReadTimeout(8000);

            int responseCode = conn.getResponseCode();
            if (responseCode != HttpURLConnection.HTTP_OK) {
                throw new Exception("HTTP " + responseCode);
            }

            BufferedReader reader = new BufferedReader(
                    new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8)
            );
            StringBuilder responseBuilder = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) {
                responseBuilder.append(line);
            }
            reader.close();

            JSONArray rootArray = new JSONArray(responseBuilder.toString());
            JSONArray segments = rootArray.getJSONArray(0);
            StringBuilder translatedBuilder = new StringBuilder();

            for (int i = 0; i < segments.length(); i++) {
                JSONArray segment = segments.getJSONArray(i);
                if (!segment.isNull(0)) {
                    translatedBuilder.append(segment.getString(0));
                }
            }

            String cleanTranslated = translatedBuilder.toString().trim();
            if (cleanTranslated.isEmpty()) {
                throw new Exception("Empty translation result");
            }

            String detectedLang = sl;
            if (rootArray.length() > 2 && !rootArray.isNull(2)) {
                String serverLang = rootArray.getString(2);
                if (serverLang != null && !serverLang.trim().isEmpty()) {
                    detectedLang = serverLang.trim();
                }
            }
            if ("fil".equalsIgnoreCase(detectedLang)
                    || "id".equalsIgnoreCase(detectedLang)
                    || "ms".equalsIgnoreCase(detectedLang)) {
                detectedLang = "tl";
            }

            return new TranslationOutcome(cleanTranslated, detectedLang);
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
    }

    private static class TranslationOutcome {
        final String translatedText;
        final String detectedSourceLang;

        TranslationOutcome(String translatedText, String detectedSourceLang) {
            this.translatedText = translatedText;
            this.detectedSourceLang = detectedSourceLang;
        }
    }

    private static class AppsScriptResult {
        final String translatedText;
        final String detectedSourceLang;

        AppsScriptResult(String translatedText, String detectedSourceLang) {
            this.translatedText = translatedText;
            this.detectedSourceLang = detectedSourceLang;
        }
    }

    public void close() {
        networkExecutor.shutdownNow();
        if (languageIdentifier != null) {
            languageIdentifier.close();
        }
    }
}
