package in.tapvoice.app;

import android.content.SharedPreferences;
import java.util.*;

final class Lex {
  static final String[] TOPICS = {
    "Food and drinks|Comfort|Personal needs|People|Environment|Entertainment|Feelings|Social"
        + " interaction|My words",
    "खाना और पेय|आराम|निजी ज़रूरतें|लोग|आसपास|मनोरंजन|भावनाएँ|बातचीत|मेरे शब्द",
    "ഭക്ഷണവും പാനീയവും|സൗകര്യം|സ്വകാര്യ ആവശ്യങ്ങൾ|ആളുകൾ|ചുറ്റുപാട്|വിനോദം|വികാരങ്ങൾ|സംസാരം|എന്റെ"
        + " വാക്കുകൾ",
    "உணவும் பானமும்|வசதி|தனிப்பட்ட தேவைகள்|மக்கள்|சுற்றுப்புறம்|பொழுதுபோக்கு|உணர்வுகள்|உரையாடல்|என்"
        + " சொற்கள்"
  };
  static final String[][] WORDS = {
    {
      "Water|Tea|Coffee|Breakfast|Lunch|Hungry|Thirsty",
      "पानी|चाय|कॉफ़ी|नाश्ता|दोपहर का खाना|भूख|प्यास",
      "വെള്ളം|ചായ|കാപ്പി|പ്രഭാതഭക്ഷണം|ഉച്ചഭക്ഷണം|വിശപ്പ്|ദാഹം",
      "தண்ணீர்|தேநீர்|காபி|காலை உணவு|மதிய உணவு|பசி|தாகம்"
    },
    {
      "Pillow|Blanket|Position|Temperature|Chair|Fan",
      "तकिया|कंबल|स्थिति|तापमान|कुर्सी|पंखा",
      "തലയണ|പുതപ്പ്|കിടപ്പ്|താപനില|കസേര|ഫാൻ",
      "தலையணை|போர்வை|நிலை|வெப்பநிலை|நாற்காலி|மின்விசிறி"
    },
    {
      "Washroom|Change clothes|Wash hands|Assistance|Privacy",
      "शौचालय|कपड़े बदलना|हाथ धोना|मदद|एकांत",
      "ശുചിമുറി|വസ്ത്രം മാറ്റുക|കൈ കഴുകുക|സഹായം|സ്വകാര്യത",
      "கழிப்பறை|உடை மாற்றுதல்|கை கழுவுதல்|உதவி|தனிமை"
    },
    {
      "Mother|Father|Family|Friend|Caregiver|Someone nearby",
      "माँ|पिता|परिवार|दोस्त|देखभाल करने वाले|कोई पास में",
      "അമ്മ|അച്ഛൻ|കുടുംബം|സുഹൃത്ത്|പരിചാരകൻ|അടുത്തുള്ള ഒരാൾ",
      "அம்மா|அப்பா|குடும்பம்|நண்பர்|பராமரிப்பாளர்|அருகில் உள்ளவர்"
    },
    {
      "Lights|Window|Door|Television|Noise|Room",
      "बत्ती|खिड़की|दरवाज़ा|टीवी|शोर|कमरा",
      "വിളക്ക്|ജനൽ|വാതിൽ|ടിവി|ശബ്ദം|മുറി",
      "விளக்கு|சன்னல்|கதவு|தொலைக்காட்சி|சத்தம்|அறை"
    },
    {
      "Music|Movie|Reading|Games|Stories|Conversation",
      "संगीत|फ़िल्म|पढ़ना|खेल|कहानियाँ|बातचीत",
      "സംഗീതം|സിനിമ|വായന|കളികൾ|കഥകൾ|സംഭാഷണം",
      "இசை|திரைப்படம்|வாசிப்பு|விளையாட்டு|கதைகள்|பேச்சு"
    },
    {
      "Happy|Sad|Worried|Lonely|Tired|Frustrated",
      "खुश|उदास|चिंतित|अकेला|थका हुआ|परेशान",
      "സന്തോഷം|സങ്കടം|ആശങ്ക|ഏകാന്തത|ക്ഷീണം|നിരാശ",
      "மகிழ்ச்சி|சோகம்|கவலை|தனிமை|சோர்வு|விரக்தி"
    },
    {
      "Thank you|Apologise|Greeting|Question|Opinion|Conversation",
      "धन्यवाद|माफ़ी|नमस्ते|सवाल|राय|बातचीत",
      "നന്ദി|ക്ഷമാപണം|നമസ്കാരം|ചോദ്യം|അഭിപ്രായം|സംഭാഷണം",
      "நன்றி|மன்னிப்பு|வணக்கம்|கேள்வி|கருத்து|உரையாடல்"
    }
  };
  static final String[] DETAILS = {
    "Cold|Warm|More|Less|Later|Now|Higher|Lower|Softer|Louder|Call|Bring|Open|Close|On|Off|Adjust|Another|Please",
    "ठंडा|गर्म|ज़्यादा|कम|बाद में|अभी|ऊपर|नीचे|धीरे|तेज़|फ़ोन करें|लाएँ|खोलें|बंद करें|चालू|बंद|ठीक"
        + " करें|दूसरा|कृपया",
    "തണുത്തത്|ചൂടുള്ളത്|കൂടുതൽ|കുറച്ച്|പിന്നീട്|ഇപ്പോൾ|ഉയർത്തുക|താഴ്ത്തുക|പതുക്കെ|ഉച്ചത്തിൽ|വിളിക്കുക|കൊണ്ടുവരുക|തുറക്കുക|അടയ്ക്കുക|ഓൺ|ഓഫ്|ക്രമീകരിക്കുക|മറ്റൊന്ന്|ദയവായി",
    "குளிர்|சூடு|அதிகம்|குறைவு|பிறகு|இப்போது|உயரமாக|கீழே|மெதுவாக|சத்தமாக|அழைக்கவும்|கொண்டு"
        + " வாருங்கள்|திறக்கவும்|மூடவும்|இயக்கு|நிறுத்து|சரிசெய்|இன்னொன்று|தயவுசெய்து"
  };
  static final String[] QUESTIONS = {
    "What time is it?|When will we have lunch?|Can we talk for a while?|Is anyone visiting today?",
    "कितने बजे हैं?|हम दोपहर का खाना कब खाएँगे?|क्या हम थोड़ी देर बात कर सकते हैं?|क्या आज कोई"
        + " मिलने आ रहा है?",
    "സമയം എത്രയായി?|എപ്പോഴാണ് ഉച്ചഭക്ഷണം?|അല്പം സംസാരിക്കാമോ?|ഇന്ന് ആരെങ്കിലും വരുമോ?",
    "மணி என்ன?|மதிய உணவு எப்போது?|சிறிது நேரம் பேசலாமா?|இன்று யாராவது வருகிறார்களா?"
  };
  static final int BACK = 0,
      RESET = 1,
      FINISH = 2,
      STOP = 3,
      ASK = 4,
      SPELL = 5,
      ADD = 6,
      UNDO = 7,
      OTHER = 8,
      EXACT = 9,
      PREVIEW = 10,
      WAIT = 11,
      LOCAL = 12,
      DELIVERED = 13,
      CARE = 14,
      WITHDRAW = 15,
      LOST = 16,
      CANCEL = 17,
      RESUME = 18,
      NEW = 19,
      DELETE = 20,
      SPACE = 21,
      DONE = 22,
      CONTINUE = 23,
      EXPIRE = 24,
      CONFIRM = 25,
      TOPIC = 26,
      DETAIL = 27,
      SENT = 28,
      RELATED = 29,
      REPEAT = 30,
      WITHDRAWN = 31;
  static final String[] NAV = {
    "Back|Start again|Finish|Stop listening|Ask something|Spell something|Add a detail|Undo last"
        + " word|Something else|Use exact words|Preview. Tap after the tone to confirm.|Preparing"
        + " suggestions. Tap after the tone to skip.|Spoken here only.|Delivered. Waiting for a"
        + " reply.|Your caregiver says|Withdraw message|Connection lost. No reply"
        + " confirmed.|Cancelled|Continue my thought|New topic|Delete|Space|Use"
        + " spelling|Continue|Listening ends in thirty seconds.|Confirm|Choose a topic|Choose a"
        + " detail|Sending|Follow up|Repeat|Message withdrawn",
    "पीछे|फिर से शुरू करें|समाप्त|सुनना बंद करें|कुछ पूछें|शब्द लिखें|जानकारी जोड़ें|पिछला शब्द"
        + " हटाएँ|कुछ और|मेरे शब्द बोलें|सुनें। ध्वनि के बाद पुष्टि करें।|सुझाव बन रहे हैं। छोड़ने"
        + " के लिए टैप करें।|सिर्फ़ यहाँ बोला गया।|पहुँच गया। जवाब की प्रतीक्षा है।|आपकी देखभाल"
        + " करने वालों का जवाब|संदेश वापस लें|संपर्क टूटा। जवाब नहीं मिला।|रद्द|पिछली बात जारी"
        + " रखें|नया विषय|मिटाएँ|खाली जगह|शब्द चुनें|जारी रखें|तीस सेकंड में सत्र समाप्त"
        + " होगा।|पुष्टि करें|विषय चुनें|विवरण चुनें|भेज रहे हैं|आगे की बात|दोहराएँ|संदेश वापस लिया"
        + " गया",
    "പിന്നോട്ട്|വീണ്ടും തുടങ്ങുക|അവസാനിപ്പിക്കുക|കേൾക്കുന്നത് നിർത്തുക|ചോദ്യം ചോദിക്കുക|അക്ഷരങ്ങൾ"
        + " തിരഞ്ഞെടുക്കുക|കൂടുതൽ വിവരങ്ങൾ|അവസാന വാക്ക് നീക്കുക|മറ്റൊന്ന്|എന്റെ വാക്കുകൾ"
        + " പറയുക|കേൾക്കൂ. ശബ്ദത്തിനു ശേഷം തട്ടി ഉറപ്പിക്കുക.|നിർദ്ദേശങ്ങൾ തയ്യാറാക്കുന്നു."
        + " ഒഴിവാക്കാൻ തട്ടുക.|ഇവിടെ മാത്രം പറഞ്ഞു.|എത്തി. മറുപടി"
        + " കാത്തിരിക്കുന്നു.|പരിചരിക്കുന്നയാളുടെ മറുപടി|സന്ദേശം പിൻവലിക്കുക|ബന്ധം നഷ്ടപ്പെട്ടു."
        + " മറുപടി ലഭിച്ചില്ല.|റദ്ദാക്കി|തുടരുക|പുതിയ വിഷയം|മായ്ക്കുക|ഇടം|വാക്ക്"
        + " ഉപയോഗിക്കുക|തുടരുക|മുപ്പത് സെക്കൻഡിൽ കേൾക്കുന്നത് അവസാനിക്കും.|ഉറപ്പിക്കുക|വിഷയം"
        + " തിരഞ്ഞെടുക്കുക|വിവരം തിരഞ്ഞെടുക്കുക|അയയ്ക്കുന്നു|തുടർ സന്ദേശം|ആവർത്തിക്കുക|സന്ദേശം"
        + " പിൻവലിച്ചു",
    "பின்னால்|மீண்டும் தொடங்கு|முடி|கேட்பதை நிறுத்து|கேள்வி கேள்|எழுத்துகளைத் தேர்வு செய்|விவரம்"
        + " சேர்|கடைசி சொல்லை நீக்கு|வேறு ஏதாவது|என் சொற்களைப் பயன்படுத்து|முன்னோட்டம். ஒலிக்குப்"
        + " பிறகு தட்டி உறுதி செய்யவும்.|பரிந்துரைகள் தயாராகின்றன. தவிர்க்கத் தட்டவும்.|இங்கே"
        + " மட்டும் சொல்லப்பட்டது.|சென்றடைந்தது. பதிலுக்காகக் காத்திருக்கிறது.|உங்கள்"
        + " பராமரிப்பாளரின் பதில்|செய்தியைத் திரும்பப் பெறு|இணைப்பு துண்டிக்கப்பட்டது. பதில்"
        + " கிடைக்கவில்லை.|ரத்து செய்யப்பட்டது|தொடரவும்|புதிய தலைப்பு|அழி|இடைவெளி|சொல்லைப்"
        + " பயன்படுத்து|தொடரவும்|முப்பது வினாடிகளில் கேட்பது முடியும்.|உறுதி செய்|தலைப்பைத்"
        + " தேர்ந்தெடு|விவரத்தைத் தேர்ந்தெடு|அனுப்புகிறது|தொடர்ந்து பேசு|மீண்டும்|செய்தி திரும்பப்"
        + " பெறப்பட்டது"
  };

  static String at(int l, int i) {
    return NAV[l].split("[|]")[i];
  }

  static String[] topics(int l) {
    return TOPICS[l].split("[|]");
  }

  static String[] words(int l, int t) {
    return WORDS[t][l].split("[|]");
  }

  static String key(int lang, int i) {
    return "concept." + lang + "." + i;
  }

  static String custom(SharedPreferences p, int l, int i) {
    return p.getString(key(l, i), "");
  }

  static String label(SharedPreferences p, int l, int id) {
    if (id < 15) return topics(l)[id - 6];
    if (id >= 100) return custom(p, l, id - 100);
    return words(l, (id - 20) / 10)[id % 10];
  }

  static List<Integer> ids(SharedPreferences p, int l) {
    List<Integer> out = new ArrayList<>();
    for (int i = 0; i < 6; i++) out.add(i);
    for (int i = 0; i < 8; i++) out.add(i + 6);
    for (int t = 0; t < 8; t++)
      for (int j = 0; j < words(l, t).length; j++) out.add(20 + t * 10 + j);
    for (int i = 0; i < 8; i++) if (!custom(p, l, i).isEmpty()) out.add(100 + i);
    return out;
  }

  static boolean valid(int id) {
    return id >= 0 && id < 14
        || id >= 20 && id < 100 && id % 10 < words(0, (id - 20) / 10).length
        || id >= 100 && id < 108;
  }

  static String exact(List<String> bits) {
    return String.join(" ", bits);
  }

  static List<String> templates(int l, List<String> bits) {
    String x = exact(bits), w = bits.get(0);
    List<String> out = new ArrayList<>();
    if (l == 0) {
      String s = x.toLowerCase(Locale.ROOT);
      switch (s) {
        case "water":
          Collections.addAll(
              out,
              "I would like some water.",
              "Please bring me cold water.",
              "Please refill my water bottle.");
          break;
        case "water cold":
          out.add("Please bring me cold water.");
          break;
        case "water warm later":
          out.add("Please bring me warm water later.");
          break;
        case "pillow":
          Collections.addAll(
              out,
              "Please adjust my pillow.",
              "I would like another pillow.",
              "Please remove my pillow.");
          break;
        case "pillow higher":
          out.add("Could you raise my pillow?");
          break;
        case "music softer":
          out.add("Please turn down the music.");
          break;
        case "mother call now":
          out.add("Could you call my mother now?");
          break;
        case "mother":
          Collections.addAll(
              out,
              "Could you call my mother?",
              "I would like to speak to my mother.",
              "When will my mother visit?");
          break;
        case "hungry":
        case "thirsty":
        case "happy":
        case "sad":
        case "worried":
        case "lonely":
        case "tired":
        case "frustrated":
          out.add("I feel " + s + ".");
          break;
        default:
          out.add("I'd like to talk about " + x + ".");
      }
    } else if (w.equals(words(l, 0)[0]) && bits.size() == 1)
      out.add(
          new String[] {"", "मुझे पानी चाहिए।", "എനിക്ക് വെള്ളം വേണം", "எனக்கு தண்ணீர் வேண்டும்"}
              [l]);
    else
      out.add(
          new String[] {
                    "",
                    "मुझे इस बारे में बात करनी है। ",
                    "ഇതിനെക്കുറിച്ച് സംസാരിക്കണം. ",
                    "இதைப் பற்றிப் பேச வேண்டும். "
                  }
                  [l]
              + x);
    return out;
  }
}
