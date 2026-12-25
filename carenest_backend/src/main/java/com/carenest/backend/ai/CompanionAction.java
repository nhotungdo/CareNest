package com.carenest.backend.ai;

public enum CompanionAction {
    NONE("none"),
    LOG_TO_FAMILY("log_to_family"),
    FLAG_TO_FAMILY("flag_to_family"),
    RECHECK_VITALS("recheck_vitals"),
    DRAFT_MESSAGE("draft_message"),
    REQUEST_RESTOCK("request_restock"),
    CREATE_BOOKING_DRAFT("create_booking_draft"),
    ASK_PAYMENT_METHOD("ask_payment_method"),
    CREATE_CANCEL_DRAFT("create_cancel_draft"),
    SOS("sos"),
    URGENT_CALL_FAMILY("urgent_call_family");

    private final String code;

    CompanionAction(String code) {
        this.code = code;
    }

    public String code() {
        return code;
    }
}
