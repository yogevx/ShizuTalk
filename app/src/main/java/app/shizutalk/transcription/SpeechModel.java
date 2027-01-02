package app.shizutalk.transcription;

import java.io.File;

enum SpeechModel {
    EN_RU_UK("en-ru-uk", 33_400_935L, "5215d4e6c90b9c119f1267862d83833ba5b6ea9c28c5df4ebefe4265e26f2f53"),
    EN_ES_IT_PT("en-es-it-pt", 32_201_841L, "7f2dcfcf16abd076769291aff538afa48ae08697c1ec69b90c7b9896f28b2e20"),
    FR_DE("fr-de", 32_274_593L, "bad824503ae2250abab9004e36e863746e540209e01200a2294314e185a6b226"),
    HE("he", 37_799_563L, "dcda824d137c690816796803af6dfccaab82beb3a1d9387e446803b12aa2d365"),
    AR("ar", 31_288_180L, "ab77dcb6a17fd2b4b0d0ecf1534f6b1147ab28dbabcd6e5a4c4340bdd5eeb4e3"),
    HI_MR_UR("hi-mr-ur", 31_845_582L, "e3e961db0dfb0fc7508b70015280a1e7aae97d5a458840ca08b7d475e59a94ed"),
    ID_MS("id-ms", 31_307_736L, "5f4dc3a9a59b4ffbac3dfcef3cbd487c1859cb3967f38c1400e7a85230ae7eac"),
    JA("ja", 38_764_152L, "a45ae9ceefd835f445129186d305162ee40a2c7603b2c8bd762e4a51cbb303d7"),
    TR_AZ("tr-az", 31_313_496L, "8c24de3262e4615cb0734a32be7ebf9e48eaddf60d9a9bfd4f95d16bb0691a78"),
    PL_CS_SK("pl-cs-sk", 31_813_763L, "66ecf9a7b787e9dc77e8b1eb56357e38f309101ea8c531825b34961f8da891fd"),
    NL_SV_NO_DA_IS_AF("nl-sv-no-da-is-af", 38_278_216L, "f3953e13b986071c11fc333ae6d9ca973fc0a67e9364fb5203e4ac7082e8d234"),
    BG_SR_HR_BS_SL_MK("bg-sr-hr-bs-sl-mk", 36_792_910L, "5a0818f88129b4ca15a6e5684901329a056661d9b8b8025d69ac8bb242d9d189"),
    RO_SQ("ro-sq", 36_809_390L, "3ded1e7a2330cf38ebabbf1521d90f91ab6f3c32fbf01be009910fc190546d91"),
    HU_FI_ET("hu-fi-et", 37_774_766L, "1a9748a89206e1dd0d34111d36e9c26e6ce81118da9258287601adcaaebca353"),
    EL("el", 35_845_004L, "d3f8672c1908d2bcc34c92ee33b32ea89deea0c0e94559b923d5b4a7f3cc2361"),
    LT_LV("lt-lv", 36_807_639L, "908d833e27a77289c20ff114b9567e45836d33eb7b79af037df649906b7d6991"),
    BE("be", 36_771_925L, "550c75a2e67f7d9a8f9a294a30d174ea3d4e6823035ce7905581f034c406f744"),
    KA_HY("ka-hy", 36_813_389L, "28977ea8f4dae34968e1bc8f717dc8c34773fdbad97e5991c4fa369e22e5d73b"),
    KK_KY("kk-ky", 37_766_858L, "9af0bc3bb49824d7c5e02a9f81118b19d5d8984af75479a8ab18e8e0ccc7bd12"),
    TT_BA("tt-ba", 37_754_681L, "3417ec872ce7cd9fff0935534a01d788d05b66d5c3e1b6c84f2b46d020442052"),
    UZ("uz", 34_192_838L, "28593eb4d94907077162a508c3953913e25ee1ae7e1c49888812e86e4a955546"),
    TK("tk", 36_778_359L, "17c8a03f92f6a80f3d20536fea81b685b8fe801f7b2226c767cf0f27fb27c967"),
    TG("tg", 36_742_394L, "362f72d70df36b7c7dfeb78b440165d2c3035468dcb39eed0997aa371ebe2f69"),
    MN("mn", 36_715_471L, "4ad0c074a4996f2e7de27a96504b5967fb53dc218b1c701c7c7b34d87f50f295"),
    FA("fa", 35_815_690L, "88dce8f9af55e337f325834222808017fe5764a35e5a8ac52375b4779808e71f"),
    KU("ku", 36_787_158L, "142e1985f19571e75761fecd7d40d27d67f6c21090e4245cdebbb28205b08ae8"),
    AM("am", 36_730_123L, "51a75b6df8bdc1b1d220015c5a9849499dfe63b8e1c59b7e9d4fa5777f6bb827"),
    BN("bn", 35_834_382L, "acf676cdf33b97072f83224a5af7af105f1a4d86d7e448b6a4afc5d387cba791"),
    GU_BN_PA_SI_OR_AS("gu-bn-pa-si-or-as", 38_290_793L, "5199fb8981ed019731d7baa1b078043607814b9c10ee76f0ef741a4583d9c83d"),
    TA_TE_KN_ML("ta-te-kn-ml", 38_749_394L, "650a602c38c3472f0edc7aed79419fa059dc1b8887dc2e49e2333503add04853"),
    TH_LO("th-lo", 36_804_870L, "0293cfe94a3a344c308365e348570427d6436f7bcc737da961d69eedc4c2b7d8"),
    VI("vi", 36_794_068L, "57435cb0ccc03aabd571b15fe550dcb5474f7abc75d4e7f541aaa7d5cf6d25fe"),
    EN_KM("en-km", 30_127_841L, "3c967ecf85208ef859f8610084df306b844f01a82f072aeda1413f960774d590"),
    MY("my", 35_838_550L, "d0deec7b8c745e5f66424c3b98e745d300b0c5f881372a040216dfcbdffda7ce"),
    KO("ko", 37_771_646L, "90628502ceb88b0d06f7d47a0d01f2a2c5be7ff5df940050c8a58837396a24f0"),
    ZH("zh", 37_248_428L, "533cd1ccf30fc6f4e0308dfa81f80f0323bacc51a927c1850a24e7a8e176bb59"),
    YUE("yue", 39_728_127L, "8e7cce5aed5c546930259bb7f0eb5073b72194c2a403775b5b30e00c32fec29e");

    private static final String BASE =
            "https://huggingface.co/TelegramMessenger/TinyASR/resolve/688bb321efd4609a4ff1378647faba0a6ce4e48e/models/";

    final String id;
    final String baseUrl;
    final String[] files;
    final long[] fileBytes;
    final String[] sha256;

    SpeechModel(String name, long bytes, String sha256) {
        this.id = "tiny-" + name;
        this.baseUrl = BASE;
        this.files = new String[]{name + ".tzf.gz", "silero_vad.onnx.gz"};
        this.fileBytes = new long[]{bytes, 1_936_861L};
        this.sha256 = new String[]{sha256, "4f4fd094f7d05a852d037c5c190c91fd2c0b87047f4f788da63ad7322e7fbc13"};
    }

    long bytes() {
        long sum = 0;
        for (long b : fileBytes) sum += b;
        return sum;
    }

    File dir(File root) {
        return new File(root, id);
    }

    boolean isInstalled(File root) {
        for (int i = 0; i < files.length; i++) {
            File f = new File(dir(root), files[i]);
            if (!f.isFile() || f.length() != fileBytes[i]) return false;
        }
        return true;
    }

    String path(File root, int index) {
        return new File(dir(root), files[index]).getAbsolutePath();
    }

    static boolean isKnown(String dir) {
        for (SpeechModel m : values()) if (m.id.equals(dir)) return true;
        return false;
    }
}
