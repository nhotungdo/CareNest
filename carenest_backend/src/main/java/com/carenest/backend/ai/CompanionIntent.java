package com.carenest.backend.ai;

public enum CompanionIntent {
    THOI_TIET("thoi_tiet"),
    SUC_KHOE_NHE("suc_khoe_nhe"),
    NHO_NGUOI_THAN("nho_nguoi_than"),
    AN_UONG("an_uong"),
    GIAC_NGU("giac_ngu"),
    NHAC_THUOC("nhac_thuoc"),
    KE_CHUYEN("ke_chuyen"),
    CO_DON_BUON("co_don_buon"),
    DAT_DICH_VU("dat_dich_vu"),
    KHAN_CAP("khan_cap"),
    HOI_VE_AI("hoi_ve_ai"),
    CHAO_HOI("chao_hoi"),
    TRO_CHUYEN_CHUNG("tro_chuyen_chung"),
    DA_CHU_DE("da_chu_de");

    private final String code;

    CompanionIntent(String code) {
        this.code = code;
    }

    public String code() {
        return code;
    }

    public static CompanionIntent fromCode(String code) {
        if (code == null) {
            return TRO_CHUYEN_CHUNG;
        }
        for (CompanionIntent intent : values()) {
            if (intent.code.equalsIgnoreCase(code.trim())) {
                return intent;
            }
        }
        return TRO_CHUYEN_CHUNG;
    }
}
