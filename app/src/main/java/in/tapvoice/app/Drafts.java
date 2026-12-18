package in.tapvoice.app;

import java.util.*;
import java.util.regex.*;

final class Drafts {
  static final String[] NAMES = {"English", "Hindi", "Malayalam", "Tamil"};
  static final String REPLY =
      "You are the person answering. Give three possible first-person replies, each under eight"
          + " words, one per line. Example question: Do you want an apple or a banana? Example"
          + " replies: I'd like an apple. / I'd like a banana. / Neither, thank you. Never repeat"
          + " the question. Use ";
  static final String[] AGAIN = {
    "Please repeat", "फिर से कहिए", "ഒന്നുകൂടി പറയൂ", "மீண்டும் சொல்லுங்கள்"
  };
  static final String[] MORE = {
    "Something else, please", "कुछ और चाहिए", "വേറെ എന്തെങ്കിലും വേണം", "வேறு ஏதாவது வேண்டும்"
  };
  static final String[] WAIT = {
    "Please give me time",
    "मुझे थोड़ा समय दीजिए",
    "എനിക്ക് കുറച്ച് സമയം തരൂ",
    "எனக்கு சிறிது நேரம் கொடுங்கள்"
  };

  static boolean sensitive(String q) {
    return Pattern.compile(
            "(?iu)\\b(consent|agree|permission|authorize|approve|medical|hurt|pain|medicine|medication|dose|pills?|drug|treatment|operation|surgery|emergency|urgent|breath\\w*|allerg\\w*|injury|safe|die|death|resuscitate|bleeding|ambulance|sign|pay|money)\\b|दवा|सहमति|दर्द|आपात|വേദന|മരുന്ന്|സമ്മതം|അടിയന്തര|வலி|மருந்து|சம்மதம்|அவசர")
        .matcher(q)
        .find();
  }

  static String input(String s) {
    return s.replaceAll("[<>|\\p{Cc}]", " ").replaceAll("(?i)/+_*think|/+no_think", " ").trim()
        + " /no_think";
  }

  static List<String> parse(String raw, String question, int target) {
    Set<String> result = new LinkedHashSet<>();
    String cleaned = raw.replaceAll("(?s)<think>.*?</think>", "").trim();
    if (cleaned.contains("<") || cleaned.contains(">")) return new ArrayList<>();
    for (String line : cleaned.split("\\r?\\n|\\s+/\\s+")) {
      String v =
          line.trim()
              .replaceFirst("^(?:[-*•]+|\\d+[.)])\\s*", "")
              .replaceAll("^[\"“]|[\"”]$", "")
              .trim();
      if (v.isEmpty()
          || v.length() > 120
          || !CareLink.validQuestion(v)
          || v.equalsIgnoreCase(question)
          || v.matches(
              "(?i).*(https?://|www\\.|/no_think|as an ai|^here are|^answer:|^translation:).*"))
        continue;
      if (!question.isEmpty() && (v.endsWith("?") || sensitive(v))) continue;
      if (target >= 0 && !script(v, target)) continue;
      if (target >= 0) {
        boolean mixed = false;
        for (int i = 0; i < 4; i++) if (i != target && script(v, i)) mixed = true;
        if (mixed) continue;
      }
      result.add(v);
      if (result.size() == 3) break;
    }
    return new ArrayList<>(result);
  }

  static boolean script(String s, int target) {
    return Pattern.compile(
            new String[] {"[a-zA-Z]", "[\\u0900-\\u097f]", "[\\u0d00-\\u0d7f]", "[\\u0b80-\\u0bff]"}
                [target])
        .matcher(s)
        .find();
  }

  static List<String> fallback(String q, int l) {
    List<String> out = new ArrayList<>();
    if (!sensitive(q)) {
      Matcher m = Pattern.compile("(?i)\\b([a-z]{2,22}) or ([a-z]{2,22})[?.! ]*$").matcher(q);
      if (l == 0 && m.find()) {
        out.add(m.group(1) + ", please");
        out.add(m.group(2) + ", please");
      } else if (q.matches("(?i)^(do|did|are|would|can|could|shall|should|is|have|will)\\b.*")) {
        out.add(MainActivity.DEFAULTS[l][0]);
        out.add(MainActivity.DEFAULTS[l][1]);
      }
    }
    out.add(WAIT[l]);
    return out;
  }

  static final String[][] EXTRA = {
    {
      "Please turn off the light",
      "Please turn on the light",
      "I would like cold water, please",
      "Please call my mother",
      "Tea, please",
      "Coffee, please",
      "Neither, thank you",
      "Please open the window"
    },
    {
      "कृपया बत्ती बंद करें",
      "कृपया बत्ती चालू करें",
      "मुझे ठंडा पानी चाहिए",
      "कृपया मेरी माँ को फ़ोन करें",
      "चाय दीजिए",
      "कॉफ़ी दीजिए",
      "दोनों नहीं, धन्यवाद",
      "कृपया खिड़की खोलें"
    },
    {
      "ദയവായി ലൈറ്റ് ഓഫ് ചെയ്യൂ",
      "ദയവായി ലൈറ്റ് ഓൺ ചെയ്യൂ",
      "എനിക്ക് തണുത്ത വെള്ളം വേണം",
      "ദയവായി എന്റെ അമ്മയെ വിളിക്കൂ",
      "ചായ തരൂ",
      "കാപ്പി തരൂ",
      "രണ്ടും വേണ്ട, നന്ദി",
      "ദയവായി ജനൽ തുറക്കൂ"
    },
    {
      "தயவுசெய்து விளக்கை அணைக்கவும்",
      "தயவுசெய்து விளக்கை ஏற்றவும்",
      "எனக்குக் குளிர்ந்த தண்ணீர் வேண்டும்",
      "தயவுசெய்து என் அம்மாவை அழைக்கவும்",
      "தேநீர் கொடுங்கள்",
      "காபி கொடுங்கள்",
      "இரண்டும் வேண்டாம், நன்றி",
      "தயவுசெய்து ஜன்னலைத் திறக்கவும்"
    }
  };

  static String known(String v, int target) {
    for (String[][] board :
        new String[][][] {MainActivity.DEFAULTS, MainActivity.NEEDS, MainActivity.CLASSROOM, EXTRA})
      for (String[] row : board)
        for (int i = 0; i < row.length; i++)
          if (row[i].equalsIgnoreCase(v.trim().replaceFirst("[.!।]+$", "")))
            return board[target][i];
    return "";
  }
}
