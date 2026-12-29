package re.neotamia.schema.internal.regex;

import java.util.Arrays;

/**
 * The names that a Unicode property escape of ECMA-262 2025 accepts.
 *
 * <p>
 * Not an API. {@code \p{…}} names a property and a value, and an unknown name is an early error of the grammar (research.md R17): this class holds the three
 * tables the grammar needs, and nothing else. The membership of each property, the code points it covers, belongs to the translator of the patterns, which
 * reads the tables generated from the Unicode Character Database.
 *
 * <p>
 * The values and the aliases come from {@code PropertyValueAliases.txt} and {@code PropertyAliases.txt} of the Unicode Character Database 16.0.0, the version
 * of the engine of the tests (research.md R24), whose {@code gc} and {@code sc} entries are the two non-binary tables of ECMA-262. The binary table is the one
 * of the edition: the names of {@code PropertyAliases.txt} of the properties ECMA-262 lists, with their aliases, plus {@code Any}, {@code ASCII} and
 * {@code Assigned}, which have no entry there, the twenty-five properties that ECMA-262 2025 leaves out being the deprecated, the derived and the contributory
 * ones. Both files are committed under {@code src/test/resources/ucd/}, with the licence header they are published with, and {@code EcmaPropertiesTest}
 * rebuilds the three tables from them and compares, so a table that drifts from the database fails a test.
 *
 * <p>
 * The tables were checked against the engine of the tests, name by name: every name below is accepted by {@code new RegExp} in Unicode mode, and the names that
 * ECMA-262 does not hold, the two scripts that name no single script, {@code Hrkt} and {@code Katakana_Or_Hiragana}, and the aliases of the twenty-five
 * properties above, are refused by it too.
 *
 * <p>
 * Every name is case sensitive, as ECMA-262 reads them: {@code \p{lu}} and {@code \p{Script=latn}} are syntax errors.
 */
public final class EcmaProperties {

    /**
     * The values and aliases of {@code General_Category}, sorted.
     */
    static final String[] GENERAL_CATEGORY = {"C", "Cased_Letter", "Cc", "Cf", "Close_Punctuation", "Cn", "Co", "Combining_Mark", "Connector_Punctuation",
            "Control", "Cs", "Currency_Symbol", "Dash_Punctuation", "Decimal_Number", "Enclosing_Mark", "Final_Punctuation", "Format", "Initial_Punctuation",
            "L", "LC", "Letter", "Letter_Number", "Line_Separator", "Ll", "Lm", "Lo", "Lowercase_Letter", "Lt", "Lu", "M", "Mark", "Math_Symbol", "Mc", "Me",
            "Mn", "Modifier_Letter", "Modifier_Symbol", "N", "Nd", "Nl", "No", "Nonspacing_Mark", "Number", "Open_Punctuation", "Other", "Other_Letter",
            "Other_Number", "Other_Punctuation", "Other_Symbol", "P", "Paragraph_Separator", "Pc", "Pd", "Pe", "Pf", "Pi", "Po", "Private_Use", "Ps",
            "Punctuation", "S", "Sc", "Separator", "Sk", "Sm", "So", "Space_Separator", "Spacing_Mark", "Surrogate", "Symbol", "Titlecase_Letter", "Unassigned",
            "Uppercase_Letter", "Z", "Zl", "Zp", "Zs", "cntrl", "digit", "punct",};

    /**
     * The values and aliases of {@code Script} and of {@code Script_Extensions}, which share them, sorted.
     */
    static final String[] SCRIPT = {"Adlam", "Adlm", "Aghb", "Ahom", "Anatolian_Hieroglyphs", "Arab", "Arabic", "Armenian", "Armi", "Armn", "Avestan", "Avst",
            "Bali", "Balinese", "Bamu", "Bamum", "Bass", "Bassa_Vah", "Batak", "Batk", "Beng", "Bengali", "Bhaiksuki", "Bhks", "Bopo", "Bopomofo", "Brah",
            "Brahmi", "Brai", "Braille", "Bugi", "Buginese", "Buhd", "Buhid", "Cakm", "Canadian_Aboriginal", "Cans", "Cari", "Carian", "Caucasian_Albanian",
            "Chakma", "Cham", "Cher", "Cherokee", "Chorasmian", "Chrs", "Common", "Copt", "Coptic", "Cpmn", "Cprt", "Cuneiform", "Cypriot", "Cypro_Minoan",
            "Cyrillic", "Cyrl", "Deseret", "Deva", "Devanagari", "Diak", "Dives_Akuru", "Dogr", "Dogra", "Dsrt", "Dupl", "Duployan", "Egyp",
            "Egyptian_Hieroglyphs", "Elba", "Elbasan", "Elym", "Elymaic", "Ethi", "Ethiopic", "Gara", "Garay", "Geor", "Georgian", "Glag", "Glagolitic", "Gong",
            "Gonm", "Goth", "Gothic", "Gran", "Grantha", "Greek", "Grek", "Gujarati", "Gujr", "Gukh", "Gunjala_Gondi", "Gurmukhi", "Guru", "Gurung_Khema",
            "Han", "Hang", "Hangul", "Hani", "Hanifi_Rohingya", "Hano", "Hanunoo", "Hatr", "Hatran", "Hebr", "Hebrew", "Hira", "Hiragana", "Hluw", "Hmng",
            "Hmnp", "Hung", "Imperial_Aramaic", "Inherited", "Inscriptional_Pahlavi", "Inscriptional_Parthian", "Ital", "Java", "Javanese", "Kaithi", "Kali",
            "Kana", "Kannada", "Katakana", "Kawi", "Kayah_Li", "Khar", "Kharoshthi", "Khitan_Small_Script", "Khmer", "Khmr", "Khoj", "Khojki", "Khudawadi",
            "Kirat_Rai", "Kits", "Knda", "Krai", "Kthi", "Lana", "Lao", "Laoo", "Latin", "Latn", "Lepc", "Lepcha", "Limb", "Limbu", "Lina", "Linb", "Linear_A",
            "Linear_B", "Lisu", "Lyci", "Lycian", "Lydi", "Lydian", "Mahajani", "Mahj", "Maka", "Makasar", "Malayalam", "Mand", "Mandaic", "Mani", "Manichaean",
            "Marc", "Marchen", "Masaram_Gondi", "Medefaidrin", "Medf", "Meetei_Mayek", "Mend", "Mende_Kikakui", "Merc", "Mero", "Meroitic_Cursive",
            "Meroitic_Hieroglyphs", "Miao", "Mlym", "Modi", "Mong", "Mongolian", "Mro", "Mroo", "Mtei", "Mult", "Multani", "Myanmar", "Mymr", "Nabataean",
            "Nag_Mundari", "Nagm", "Nand", "Nandinagari", "Narb", "Nbat", "New_Tai_Lue", "Newa", "Nko", "Nkoo", "Nshu", "Nushu", "Nyiakeng_Puachue_Hmong",
            "Ogam", "Ogham", "Ol_Chiki", "Ol_Onal", "Olck", "Old_Hungarian", "Old_Italic", "Old_North_Arabian", "Old_Permic", "Old_Persian", "Old_Sogdian",
            "Old_South_Arabian", "Old_Turkic", "Old_Uyghur", "Onao", "Oriya", "Orkh", "Orya", "Osage", "Osge", "Osma", "Osmanya", "Ougr", "Pahawh_Hmong",
            "Palm", "Palmyrene", "Pau_Cin_Hau", "Pauc", "Perm", "Phag", "Phags_Pa", "Phli", "Phlp", "Phnx", "Phoenician", "Plrd", "Prti", "Psalter_Pahlavi",
            "Qaac", "Qaai", "Rejang", "Rjng", "Rohg", "Runic", "Runr", "Samaritan", "Samr", "Sarb", "Saur", "Saurashtra", "Sgnw", "Sharada", "Shavian", "Shaw",
            "Shrd", "Sidd", "Siddham", "SignWriting", "Sind", "Sinh", "Sinhala", "Sogd", "Sogdian", "Sogo", "Sora", "Sora_Sompeng", "Soyo", "Soyombo", "Sund",
            "Sundanese", "Sunu", "Sunuwar", "Sylo", "Syloti_Nagri", "Syrc", "Syriac", "Tagalog", "Tagb", "Tagbanwa", "Tai_Le", "Tai_Tham", "Tai_Viet", "Takr",
            "Takri", "Tale", "Talu", "Tamil", "Taml", "Tang", "Tangsa", "Tangut", "Tavt", "Telu", "Telugu", "Tfng", "Tglg", "Thaa", "Thaana", "Thai", "Tibetan",
            "Tibt", "Tifinagh", "Tirh", "Tirhuta", "Tnsa", "Todhri", "Todr", "Toto", "Tulu_Tigalari", "Tutg", "Ugar", "Ugaritic", "Unknown", "Vai", "Vaii",
            "Vith", "Vithkuqi", "Wancho", "Wara", "Warang_Citi", "Wcho", "Xpeo", "Xsux", "Yezi", "Yezidi", "Yi", "Yiii", "Zanabazar_Square", "Zanb", "Zinh",
            "Zyyy", "Zzzz",};

    /**
     * The names and aliases of the binary properties of ECMA-262 2025, sorted.
     */
    static final String[] BINARY = {"AHex", "ASCII", "ASCII_Hex_Digit", "Alpha", "Alphabetic", "Any", "Assigned", "Bidi_C", "Bidi_Control", "Bidi_M",
            "Bidi_Mirrored", "CI", "CWCF", "CWCM", "CWKCF", "CWL", "CWT", "CWU", "Case_Ignorable", "Cased", "Changes_When_Casefolded",
            "Changes_When_Casemapped", "Changes_When_Lowercased", "Changes_When_NFKC_Casefolded", "Changes_When_Titlecased", "Changes_When_Uppercased", "DI",
            "Dash", "Default_Ignorable_Code_Point", "Dep", "Deprecated", "Dia", "Diacritic", "EBase", "EComp", "EMod", "EPres", "Emoji", "Emoji_Component",
            "Emoji_Modifier", "Emoji_Modifier_Base", "Emoji_Presentation", "Ext", "ExtPict", "Extended_Pictographic", "Extender", "Gr_Base", "Gr_Ext",
            "Grapheme_Base", "Grapheme_Extend", "Hex", "Hex_Digit", "IDC", "IDS", "IDSB", "IDST", "IDS_Binary_Operator", "IDS_Trinary_Operator", "ID_Continue",
            "ID_Start", "Ideo", "Ideographic", "Join_C", "Join_Control", "LOE", "Logical_Order_Exception", "Lower", "Lowercase", "Math", "NChar",
            "Noncharacter_Code_Point", "Pat_Syn", "Pat_WS", "Pattern_Syntax", "Pattern_White_Space", "QMark", "Quotation_Mark", "RI", "Radical",
            "Regional_Indicator", "SD", "STerm", "Sentence_Terminal", "Soft_Dotted", "Term", "Terminal_Punctuation", "UIdeo", "Unified_Ideograph", "Upper",
            "Uppercase", "VS", "Variation_Selector", "WSpace", "White_Space", "XIDC", "XIDS", "XID_Continue", "XID_Start", "space",};

    private EcmaProperties() {}

    /**
     * Tells whether a text is a value or an alias of {@code General_Category}.
     *
     * @param value the text, for example {@code L}, {@code Letter} or {@code Lu}
     * @return {@code true} if the table holds it
     */
    public static boolean isGeneralCategory(String value) {
        return Arrays.binarySearch(GENERAL_CATEGORY, value) >= 0;
    }

    /**
     * Tells whether a text is a value or an alias of {@code Script}, which {@code Script_Extensions} shares.
     *
     * @param value the text, for example {@code Latn} or {@code Latin}
     * @return {@code true} if the table holds it
     */
    public static boolean isScript(String value) {
        return Arrays.binarySearch(SCRIPT, value) >= 0;
    }

    /**
     * Tells whether a text is the name or the alias of a binary property of ECMA-262 2025.
     *
     * @param value the text, for example {@code Alphabetic} or {@code Alpha}
     * @return {@code true} if the table holds it
     */
    public static boolean isBinaryProperty(String value) {
        return Arrays.binarySearch(BINARY, value) >= 0;
    }
}
