package com.loyu3c.rental;
import org.json.*;
/** Reporting classification only. Excluded real cash movements still affect account balances. */
final class MovementStats {
    static boolean excluded(JSONObject row){return row.optBoolean("excludeFromTotals",false);}
    static void validate(JSONObject row)throws JSONException{
        if(row.has("excludeFromTotals")&&!(row.get("excludeFromTotals") instanceof Boolean))throw new IllegalArgumentException("不列入收支統計設定必須為勾選值");
    }
    static String label(JSONObject row){return excluded(row)?"不計收支":"計入收支";}
}
