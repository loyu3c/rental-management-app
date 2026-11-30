package com.loyu3c.rental;
import org.json.*;import org.junit.Test;import static org.junit.Assert.*;import java.io.*;import java.util.*;import java.util.zip.*;
public class MovementStatsTest {
    private JSONArray empty(){return new JSONArray();}
    private JSONObject income()throws Exception{return Income.create("2026-11-15","bank","其他收入","外部帳戶轉入",3000).put("excludeFromTotals",true);}
    private JSONObject expense()throws Exception{return Bookkeeping.expense("2026-11-15","bank","repair","轉至外部帳戶",1000,new JSONArray().put(new JSONObject().put("propertyId","p").put("amount",1000))).put("excludeFromTotals",true);}
    private JSONObject backup()throws Exception{return new JSONObject().put("version",15).put("accounts",new JSONArray().put(new JSONObject().put("id","bank").put("name","銀行").put("start","2026-11-01").put("opening",100))).put("properties",new JSONArray().put(new JSONObject().put("id","p").put("name","物件"))).put("incomes",new JSONArray().put(income())).put("expenses",new JSONArray().put(expense())).put("expenseCategories",ExpenseCategories.defaults()).put("transfers",empty()).put("leases",empty()).put("meterReadings",empty());}
    @Test public void excludedIncomeExpenseRemainRealCashButDoNotAffectStatistics()throws Exception{
        JSONObject b=backup();JSONArray in=b.getJSONArray("incomes"),ex=b.getJSONArray("expenses");JSONObject account=b.getJSONArray("accounts").getJSONObject(0);
        assertEquals(0,Income.total(in,"2026-11-01","2026-11-30",null));assertEquals(3000,Income.cashTotal(in,"2026-11-01","2026-11-30","bank"));assertEquals(0,Bookkeeping.expenseTotal(ex,"2026-11-01","2026-11-30",null));assertEquals(0,Bookkeeping.expenseTotal(ex,"2026-11-01","2026-11-30","p"));
        assertEquals(2100,Bookkeeping.balance(account,"2026-11-30",empty(),ex,empty(),empty(),empty(),in));
        JSONObject report=LedgerReport.build(b,"",0,"",false);assertEquals(2,report.getJSONArray("items").length());assertEquals(0,report.getLong("income"));assertEquals(0,report.getLong("expense"));assertTrue(report.getJSONArray("items").getJSONObject(0).getBoolean("excluded"));assertEquals(2,LedgerReport.select(b,"",0,"不計收支",false).size());
    }
    @Test public void changingClassificationKeepsHistoryAndNeverChangesBalance()throws Exception{
        JSONObject first=income(),replacement=new JSONObject(first.toString()).put("excludeFromTotals",false);JSONArray rows=ExpenseEdits.replace(new JSONArray().put(first),first,replacement,"2026-11-30T00:00:00Z");
        assertTrue(rows.getJSONObject(0).getJSONArray("history").getJSONObject(0).getJSONObject("previous").getBoolean("excludeFromTotals"));assertEquals(3000,Income.total(rows,"2026-11-01","2026-11-30",null));assertEquals(3000,Income.cashTotal(rows,"2026-11-01","2026-11-30",null));
        JSONObject b=backup().put("incomes",rows);Income.validate(b);
        rows.getJSONObject(0).put("void",true).put("voidReason","誤登").put("voidedAt","2026-11-30T00:01:00Z");Income.validate(b);assertEquals(0,Income.cashTotal(rows,"2026-11-01","2026-11-30",null));
    }
    @Test public void legacyRowsDefaultIncludedAndInvalidFlagsAreRejected()throws Exception{
        JSONObject old=income();old.remove("excludeFromTotals");assertFalse(MovementStats.excluded(old));assertEquals(3000,Income.total(new JSONArray().put(old),"2026-11-01","2026-11-30",null));
        for(Object bad:new Object[]{"true",1,JSONObject.NULL})try{MovementStats.validate(new JSONObject().put("excludeFromTotals",bad));fail();}catch(IllegalArgumentException expected){}
    }
    @Test public void zipRoundTripKeepsExpenseIncomeAndHistoricalFlags()throws Exception{
        JSONObject b=backup(),first=b.getJSONArray("expenses").getJSONObject(0);b.put("expenses",ExpenseEdits.replace(b.getJSONArray("expenses"),first,new JSONObject(first.toString()).put("excludeFromTotals",false),"2026-11-30T00:00:00Z"));
        File dir=new File(System.getProperty("java.io.tmpdir"),"excluded-backup-"+UUID.randomUUID());dir.mkdirs();ByteArrayOutputStream out=new ByteArrayOutputStream();try{BackupArchive.write(out,b,dir);JSONObject restored=BackupArchive.read(new ByteArrayInputStream(out.toByteArray()),dir);assertEquals(b.toString(),restored.toString());assertTrue(restored.getJSONArray("incomes").getJSONObject(0).getBoolean("excludeFromTotals"));ExpenseEdits.validate(restored.getJSONArray("expenses").getJSONObject(0));}finally{dir.delete();}
    }
    @Test public void excelMarksExcludedRowsGrayWithoutConvertingNumericAmountsToText()throws Exception{
        ByteArrayOutputStream out=new ByteArrayOutputStream();LedgerReport.workbook(out,LedgerReport.build(backup(),"",0,"",false));Map<String,String> parts=new HashMap<>();try(ZipInputStream zip=new ZipInputStream(new ByteArrayInputStream(out.toByteArray()))){ZipEntry e;while((e=zip.getNextEntry())!=null){ByteArrayOutputStream bytes=new ByteArrayOutputStream();zip.transferTo(bytes);javax.xml.parsers.DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(new ByteArrayInputStream(bytes.toByteArray()));parts.put(e.getName(),bytes.toString("UTF-8"));}}
        assertTrue(parts.get("xl/styles.xml").contains("FF696969"));String sheet=parts.get("xl/worksheets/sheet2.xml");assertTrue(sheet.contains("不計收支"));assertTrue(sheet.contains("s=\"4\"><v>3000</v>"));assertTrue(sheet.contains("s=\"4\"><v>1000</v>"));
    }
}
