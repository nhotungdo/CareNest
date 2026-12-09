package com.carenest.backend.ai;

public enum CompanionAction {
    NONE("none"),
    LOG_TO_FAMILY("log_to_family"),
    FLAG_TO_FAMILY("flag_to_family"),
    RECHECK_VITALS("recheck_vitals"),
    DRAFT_MESSAGE("draft_message"),
    CONFIRM_MEDICATION_TAKEN("confirm_medication_taken"),
    REQUEST_RESTOCK("request_restock"),
    READ_REMINDER("read_reminder"),
    CREATE_BOOKING_DRAFT("create_booking_draft"),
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
