package com.loyu3c.rental;

import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.accessibilityservice.AccessibilityServiceInfo;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.json.JSONObject;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.lang.reflect.Method;
import static org.junit.Assert.*;

/** Runs on a real emulator window/IME, not a mocked EditText. Transactions use isolated test-only catalog data. */
@RunWith(AndroidJUnit4.class)
public class FormInputTest {
    private Instrumentation instrumentation;
    private MainActivity activity;
    private JSONObject lease;

    @Before public void launch() throws Exception {
        instrumentation=InstrumentationRegistry.getInstrumentation();
        Context context=instrumentation.getTargetContext();
        context.getSharedPreferences("appearance",0).edit().clear().commit();
        context.getSharedPreferences("catalog",0).edit().clear()
            .putString("properties","[{\"id\":\"p\",\"name\":\"Test property\",\"type\":\"建築物\"}]")
            .putString("units","[{\"id\":\"u\",\"propertyId\":\"p\",\"code\":\"101\",\"type\":\"房間\",\"enabled\":true}]")
            .putString("accounts","[{\"id\":\"a\",\"name\":\"Test cash\",\"type\":\"現金\",\"start\":\"2026-01-01\",\"opening\":0,\"propertyId\":\"\"}]")
            .commit();
        lease=new JSONObject("{\"id\":\"l\",\"unitId\":\"u\",\"unitCodeSnapshot\":\"101\",\"tenant\":\"Test\",\"email\":\"test@gmail.com\",\"start\":\"2026-01-01\",\"end\":\"2027-12-31\",\"rent\":8000,\"dueDay\":5,\"cycle\":\"月繳\",\"deposit\":8000,\"utilities\":\"管理者代收水電\",\"water\":200,\"electricRate\":5,\"initialMeter\":100}");
        activity=(MainActivity)instrumentation.startActivitySync(new Intent(context,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TASK));
        AccessibilityServiceInfo info=instrumentation.getUiAutomation().getServiceInfo();
        info.flags|=AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS;
        instrumentation.getUiAutomation().setServiceInfo(info);
        instrumentation.waitForIdleSync();
        // A system-launcher ANR can cover an otherwise responsive test Activity on hosted emulators.
        // Dismiss only that identified external error; App errors remain test failures.
        long readyUntil=SystemClock.uptimeMillis()+10000;boolean ready=false;
        do{AccessibilityNodeInfo root=instrumentation.getUiAutomation().getRootInActiveWindow();
            if(labelled(root,"Pixel Launcher isn't responding",false)!=null){AccessibilityNodeInfo close=labelled(root,"Close app",true);if(close!=null)close.performAction(AccessibilityNodeInfo.ACTION_CLICK);}
            else if(root!=null&&context.getPackageName().contentEquals(root.getPackageName())&&labelled(root,"暖色帳本",false)!=null){ready=true;break;}
            SystemClock.sleep(100);instrumentation.waitForIdleSync();
        }while(SystemClock.uptimeMillis()<readyUntil);
        assertTrue("The App must be foreground before testing; "+uiLabels(instrumentation.getUiAutomation().getRootInActiveWindow()),ready);
    }

    @After public void finish(){if(activity!=null)instrumentation.runOnMainSync(()->activity.finish());}

    private void open(String name,Class<?>[] types,Object... values) throws Exception {
        Method method=MainActivity.class.getDeclaredMethod(name,types);method.setAccessible(true);
        Throwable[] failure={null};instrumentation.runOnMainSync(()->{try{method.invoke(activity,values);}catch(Throwable e){failure[0]=e;}});
        if(failure[0]!=null)throw new AssertionError("Opening "+name,failure[0]);
        instrumentation.waitForIdleSync();
    }

    private AccessibilityNodeInfo editable(AccessibilityNodeInfo node,String hint){
        if(node==null)return null;
        String label=String.valueOf(node.getHintText())+" "+node.getText();
        if(node.isEditable()&&node.isEnabled()&&label.contains(hint))return node;
        for(int i=0;i<node.getChildCount();i++){AccessibilityNodeInfo found=editable(node.getChild(i),hint);if(found!=null)return found;}
        return null;
    }

    private AccessibilityNodeInfo activeAppRoot(){
        AccessibilityNodeInfo root=instrumentation.getUiAutomation().getRootInActiveWindow();
        if(labelled(root,"Pixel Launcher isn't responding",false)!=null){AccessibilityNodeInfo close=labelled(root,"Close app",true);if(close!=null){close.performAction(AccessibilityNodeInfo.ACTION_CLICK);instrumentation.waitForIdleSync();SystemClock.sleep(100);root=instrumentation.getUiAutomation().getRootInActiveWindow();}}
        return root;
    }

    private AccessibilityNodeInfo awaitField(String hint){
        long until=SystemClock.uptimeMillis()+8000;
        do{AccessibilityNodeInfo field=editable(activeAppRoot(),hint);if(field!=null)return field;SystemClock.sleep(100);}while(SystemClock.uptimeMillis()<until);
        throw new AssertionError("No editable field: "+hint);
    }

    private void typeWithKeyboard(String hint){
        AccessibilityNodeInfo field=awaitField(hint);
        assertTrue("Field click",field.performAction(AccessibilityNodeInfo.ACTION_CLICK));
        long until=SystemClock.uptimeMillis()+8000;boolean keyboard=false;
        long nextTap=SystemClock.uptimeMillis()+500;
        do{activeAppRoot();for(AccessibilityWindowInfo window:instrumentation.getUiAutomation().getWindows())if(window.getType()==AccessibilityWindowInfo.TYPE_INPUT_METHOD)keyboard=true;if(keyboard)break;if(SystemClock.uptimeMillis()>=nextTap){if(field.refresh())field.performAction(AccessibilityNodeInfo.ACTION_CLICK);nextTap=SystemClock.uptimeMillis()+500;}SystemClock.sleep(100);}while(SystemClock.uptimeMillis()<until);
        assertTrue("Tapping "+hint+" must show the soft keyboard",keyboard);
        instrumentation.sendStringSync("123");instrumentation.waitForIdleSync();
        until=SystemClock.uptimeMillis()+8000;String actual="<stale>";
        do{if(field.refresh())actual=String.valueOf(field.getText());if(actual.contains("123"))break;SystemClock.sleep(100);}while(SystemClock.uptimeMillis()<until);
        assertTrue("Actual typed characters must reach "+hint+"; observed="+actual,actual.contains("123"));
        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);
        long hiddenUntil=SystemClock.uptimeMillis()+5000;boolean keyboardVisible;
        do{keyboardVisible=false;for(AccessibilityWindowInfo window:instrumentation.getUiAutomation().getWindows())if(window.getType()==AccessibilityWindowInfo.TYPE_INPUT_METHOD)keyboardVisible=true;if(!keyboardVisible)break;SystemClock.sleep(100);}while(SystemClock.uptimeMillis()<hiddenUntil);
        assertFalse("Back must dismiss the keyboard before inspecting the form footer",keyboardVisible);instrumentation.waitForIdleSync();SystemClock.sleep(250);instrumentation.waitForIdleSync();
    }

    @Test public void newPropertyAcceptsText() throws Exception {
        open("addProperty",new Class<?>[]{});typeWithKeyboard("不動產名稱");
    }
    @Test public void billAcceptsMeterNumber() throws Exception {
        open("billingForm",new Class<?>[]{JSONObject.class},lease);typeWithKeyboard("本期電表");
    }
    @Test public void newLeaseAcceptsTenantText() throws Exception {
        JSONObject unit=new JSONObject("{\"id\":\"u\",\"propertyId\":\"p\",\"code\":\"101\",\"type\":\"房間\",\"enabled\":true}");
        open("addLease",new Class<?>[]{JSONObject.class},unit);typeWithKeyboard("租客姓名");
    }
    @Test public void expenseAcceptsDescriptionText() throws Exception {
        open("expenseForm",new Class<?>[]{});typeWithKeyboard("項目／備註");
    }

    private AccessibilityNodeInfo labelled(AccessibilityNodeInfo node,String label,boolean clickable){
        if(node==null)return null;
        String text=String.valueOf(node.getText())+" "+node.getContentDescription();
        if(text.contains(label)&&(!clickable||node.isClickable()))return node;
        for(int i=0;i<node.getChildCount();i++){AccessibilityNodeInfo found=labelled(node.getChild(i),label,clickable);if(found!=null)return found;}
        return null;
    }
    private AccessibilityNodeInfo awaitLabel(String label,boolean clickable){
        long until=SystemClock.uptimeMillis()+8000;
        do{AccessibilityNodeInfo node=labelled(activeAppRoot(),label,clickable);if(node!=null)return node;SystemClock.sleep(100);}while(SystemClock.uptimeMillis()<until);
        try{reviewScreenshot("failed-ui.png");}catch(Exception ignored){}
        throw new AssertionError("Missing UI label: "+label+"; active window: "+uiLabels(instrumentation.getUiAutomation().getRootInActiveWindow()));
    }
    @Test public void resetSearchRestoresExpenseWithoutChangingLedger() throws Exception {
        Context context=instrumentation.getTargetContext();
        String records="[{\"id\":\"e\",\"date\":\"2026-10-01\",\"accountId\":\"a\",\"category\":\"repair\",\"description\":\"Repair check\",\"amount\":900,\"splits\":[{\"propertyId\":\"p\",\"amount\":900}]}]";
        context.getSharedPreferences("catalog",0).edit().putString("expenses",records).commit();
        java.lang.reflect.Field selected=MainActivity.class.getDeclaredField("selected");selected.setAccessible(true);
        instrumentation.runOnMainSync(()->{try{selected.setInt(activity,2);}catch(Exception e){throw new RuntimeException(e);}});
        open("render",new Class<?>[]{});
        assertTrue(awaitLabel("搜尋與篩選",true).performAction(AccessibilityNodeInfo.ACTION_CLICK));
        typeWithKeyboard("搜尋項目");
        awaitLabel("沒有符合條件的紀錄",false);
        assertTrue(awaitLabel("重設搜尋與篩選",true).performAction(AccessibilityNodeInfo.ACTION_CLICK));
        awaitLabel("Repair check",false);
        assertEquals(records,context.getSharedPreferences("catalog",0).getString("expenses",null));
    }
    @Test public void photoOpensInsideAppAndBackReturnsToSource() throws Exception {
        Context context=instrumentation.getTargetContext();
        Method photoDir=MainActivity.class.getDeclaredMethod("photoDir");photoDir.setAccessible(true);
        java.io.File dir=(java.io.File)photoDir.invoke(activity);dir.mkdirs();java.io.File file=new java.io.File(dir,"viewer-test.jpg");
        android.graphics.Bitmap bitmap=android.graphics.Bitmap.createBitmap(64,96,android.graphics.Bitmap.Config.ARGB_8888);
        try(java.io.FileOutputStream out=new java.io.FileOutputStream(file)){bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG,90,out);}finally{bitmap.recycle();}
        try{
            open("viewMeterPhoto",new Class<?>[]{String.class},file.getName());
            awaitLabel("照片大圖",false);
            assertEquals(context.getPackageName(),String.valueOf(instrumentation.getUiAutomation().getRootInActiveWindow().getPackageName()));
            instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);instrumentation.waitForIdleSync();
            AccessibilityNodeInfo source=awaitLabel("暖色帳本",false);
            assertEquals(context.getPackageName(),String.valueOf(source.getPackageName()));
            assertNull(labelled(instrumentation.getUiAutomation().getRootInActiveWindow(),"照片大圖",false));
        }finally{file.delete();}
    }

    @Test public void refundReasonAcceptsInputWithoutPostingMoney() throws Exception {
        Context context=instrumentation.getTargetContext();
        JSONObject receipt=new JSONObject("{\"id\":\"R\",\"leaseId\":\"l\",\"date\":\"2026-01-01\",\"account\":\"Test cash\",\"accountId\":\"a\",\"amount\":200,\"allocations\":[],\"note\":\"\"}");
        String before=new org.json.JSONArray().put(receipt).toString();
        context.getSharedPreferences("catalog",0).edit().putString("leases",new org.json.JSONArray().put(lease).toString()).putString("receipts",before).commit();
        open("rentRefundForm",new Class<?>[]{JSONObject.class},receipt);typeWithKeyboard("退款原因");
        assertEquals(before,context.getSharedPreferences("catalog",0).getString("receipts",null));
    }
    @Test public void voidExpenseStartsCollapsedAndCanExpandReason() throws Exception {
        Context context=instrumentation.getTargetContext();
        String records="[{\"id\":\"e\",\"date\":\"2026-10-01\",\"accountId\":\"a\",\"category\":\"repair\",\"description\":\"Wrong expense\",\"amount\":900,\"void\":true,\"voidReason\":\"Duplicate entry\",\"splits\":[{\"propertyId\":\"p\",\"amount\":900}]}]";
        context.getSharedPreferences("catalog",0).edit().putString("expenses",records).commit();
        java.lang.reflect.Field selected=MainActivity.class.getDeclaredField("selected");selected.setAccessible(true);
        instrumentation.runOnMainSync(()->{try{selected.setInt(activity,2);}catch(Exception e){throw new RuntimeException(e);}});open("render",new Class<?>[]{});
        assertNull(labelled(instrumentation.getUiAutomation().getRootInActiveWindow(),"Duplicate entry",false));
        assertTrue(awaitLabel("已撤銷／作廢",true).performAction(AccessibilityNodeInfo.ACTION_CLICK));awaitLabel("Duplicate entry",false);
        assertEquals(records,context.getSharedPreferences("catalog",0).getString("expenses",null));
    }

    @Test public void compactLedgerShowsMoreRowsAndOpensFullDetailsAndExport() throws Exception {
        Context context=instrumentation.getTargetContext();org.json.JSONArray rows=new org.json.JSONArray();
        for(int i=0;i<25;i++)rows.put(new JSONObject().put("id","e"+i).put("date","2026-11-28").put("accountId","a").put("category","repair").put("description",i==0?"Repair check with a very long description to inspect in full detail":"Repair check "+i).put("amount",900+i).put("splits",new org.json.JSONArray().put(new JSONObject().put("propertyId","p").put("amount",900+i))));
        String before=rows.toString();context.getSharedPreferences("catalog",0).edit().putString("expenses",before).commit();
        java.lang.reflect.Field selected=MainActivity.class.getDeclaredField("selected");selected.setAccessible(true);
        instrumentation.runOnMainSync(()->{try{selected.setInt(activity,2);}catch(Exception e){throw new RuntimeException(e);}});open("render",new Class<?>[]{});
        awaitLabel("Repair check",false);awaitLabel("匯出",true);assertNull(labelled(instrumentation.getUiAutomation().getRootInActiveWindow(),"此筆紀錄更多操作",true));
        android.content.ContentValues picture=new android.content.ContentValues();picture.put(android.provider.MediaStore.Images.Media.DISPLAY_NAME,"compact-ledger.png");picture.put(android.provider.MediaStore.Images.Media.MIME_TYPE,"image/png");picture.put(android.provider.MediaStore.Images.Media.RELATIVE_PATH,"Pictures/RentalUiReview");android.net.Uri screenshot=context.getContentResolver().insert(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI,picture);assertNotNull(screenshot);android.graphics.Bitmap screen=instrumentation.getUiAutomation().takeScreenshot();try(java.io.OutputStream out=context.getContentResolver().openOutputStream(screenshot)){assertNotNull(out);assertTrue(screen.compress(android.graphics.Bitmap.CompressFormat.PNG,100,out));}finally{screen.recycle();}
        assertTrue(awaitLabel("開啟收支全貌檢視",true).performAction(AccessibilityNodeInfo.ACTION_CLICK));awaitLabel("收支全貌",false);assertTrue("Overview should show at least seven records",awaitLabel("Repair check 6",false).isVisibleToUser());
        android.content.ContentValues whole=new android.content.ContentValues();whole.put(android.provider.MediaStore.Images.Media.DISPLAY_NAME,"ledger-overview.png");whole.put(android.provider.MediaStore.Images.Media.MIME_TYPE,"image/png");whole.put(android.provider.MediaStore.Images.Media.RELATIVE_PATH,"Pictures/RentalUiReview");android.net.Uri wholeUri=context.getContentResolver().insert(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI,whole);android.graphics.Bitmap wholeScreen=instrumentation.getUiAutomation().takeScreenshot();try(java.io.OutputStream out=context.getContentResolver().openOutputStream(wholeUri)){wholeScreen.compress(android.graphics.Bitmap.CompressFormat.PNG,100,out);}finally{wholeScreen.recycle();}instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);instrumentation.waitForIdleSync();
        AccessibilityNodeInfo entry=awaitLabel("Repair check with a very long description",false);while(entry!=null&&!entry.isClickable())entry=entry.getParent();assertNotNull("Row must open details",entry);assertTrue(entry.performAction(AccessibilityNodeInfo.ACTION_CLICK));awaitLabel("with a very long description",false);
        assertTrue(awaitLabel("此筆支出的更多操作",true).performAction(AccessibilityNodeInfo.ACTION_CLICK));awaitLabel("修改",false);awaitLabel("撤銷",false);instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);instrumentation.waitForIdleSync();awaitLabel("此筆支出的更多操作",true);instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);instrumentation.waitForIdleSync();awaitLabel("收支紀錄",false);
        assertTrue(awaitLabel("匯出",true).performAction(AccessibilityNodeInfo.ACTION_CLICK));awaitLabel("檔案格式",false);awaitLabel("包含已撤銷紀錄",false);instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);instrumentation.waitForIdleSync();assertEquals(before,context.getSharedPreferences("catalog",0).getString("expenses",null));
    }

    private String uiLabels(AccessibilityNodeInfo node){if(node==null)return "<no active window>";StringBuilder value=new StringBuilder();appendLabels(node,value);return value.toString();}
    private void appendLabels(AccessibilityNodeInfo node,StringBuilder out){if(node==null||out.length()>8000)return;out.append("[").append(node.getText()).append(" | ").append(node.getContentDescription()).append("]");for(int i=0;i<node.getChildCount();i++)appendLabels(node.getChild(i),out);}
    private void reviewScreenshot(String name)throws Exception{
        instrumentation.waitForIdleSync();SystemClock.sleep(250);instrumentation.waitForIdleSync();
        Context context=instrumentation.getTargetContext();android.content.ContentValues values=new android.content.ContentValues();values.put(android.provider.MediaStore.Images.Media.DISPLAY_NAME,name);values.put(android.provider.MediaStore.Images.Media.MIME_TYPE,"image/png");values.put(android.provider.MediaStore.Images.Media.RELATIVE_PATH,"Pictures/RentalUiReview");android.net.Uri uri=context.getContentResolver().insert(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI,values);assertNotNull(uri);android.graphics.Bitmap bitmap=instrumentation.getUiAutomation().takeScreenshot();try(java.io.OutputStream out=context.getContentResolver().openOutputStream(uri)){assertNotNull(out);assertTrue(bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG,100,out));}finally{bitmap.recycle();}
    }
    private void listSection(int page,int section)throws Exception{
        java.lang.reflect.Field selected=MainActivity.class.getDeclaredField("selected"),sections=MainActivity.class.getDeclaredField("sections");selected.setAccessible(true);sections.setAccessible(true);instrumentation.runOnMainSync(()->{try{selected.setInt(activity,page);((int[])sections.get(activity))[page]=section;}catch(Exception e){throw new RuntimeException(e);}});open("render",new Class<?>[]{});
    }
    @Test public void compactRentPaymentsAndAccountsKeepDetailsAndTotals()throws Exception{
        Context context=instrumentation.getTargetContext();org.json.JSONArray leases=new org.json.JSONArray(),units=new org.json.JSONArray(),accounts=new org.json.JSONArray(),receipts=new org.json.JSONArray(),deposits=new org.json.JSONArray();
        for(int i=0;i<10;i++){
            String code=String.format(java.util.Locale.US,"T%02d",i);leases.put(new JSONObject(lease.toString()).put("id","l"+i).put("unitId","u"+i).put("unitCodeSnapshot",code).put("tenant","租客"+i));units.put(new JSONObject().put("id","u"+i).put("propertyId","p").put("code",code).put("type","房間").put("enabled",true));accounts.put(new JSONObject().put("id","bank"+i).put("name","Bank"+i).put("type","銀行").put("start","2026-01-01").put("opening",i*100).put("propertyId",""));if(i<8)receipts.put(new JSONObject().put("id","r"+i).put("leaseId","l"+i).put("date","2026-11-15").put("accountId","bank0").put("account","Bank0").put("amount",1000).put("cash",true).put("note","完整收款備註"+i).put("allocations",new org.json.JSONArray()));
        }
        for(int i=0;i<2;i++)deposits.put(new JSONObject().put("id","d"+i).put("leaseId","l0").put("date","2026-11-14").put("accountId","bank0").put("kind",i==0?"收到押金":"退還押金").put("amount",i==0?2000:500).put("void",false).put("note","押金測試"));
        String beforeReceipts=receipts.toString(),beforeDeposits=deposits.toString();context.getSharedPreferences("catalog",0).edit().putString("leases",leases.toString()).putString("units",units.toString()).putString("accounts",accounts.toString()).putString("receipts",beforeReceipts).putString("deposits",beforeDeposits).commit();
        listSection(1,0);assertTrue("Six leases should be visible",awaitLabel("T05",false).isVisibleToUser());reviewScreenshot("rent-list.png");assertTrue(awaitLabel("T00",true).performAction(AccessibilityNodeInfo.ACTION_CLICK));awaitLabel("概況",false);instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);instrumentation.waitForIdleSync();awaitLabel("應收帳務",false);
        listSection(1,1);java.lang.reflect.Field scope=MainActivity.class.getDeclaredField("paymentScope");scope.setAccessible(true);java.lang.reflect.Field month=MainActivity.class.getDeclaredField("paymentMonth");month.setAccessible(true);instrumentation.runOnMainSync(()->{try{scope.setInt(activity,0);month.set(activity,"2026-11");}catch(Exception e){throw new RuntimeException(e);}});open("render",new Class<?>[]{});awaitLabel("淨流入 $9,500",false);assertTrue("Six payments should be visible",awaitLabel("T05",false).isVisibleToUser());reviewScreenshot("payment-list.png");assertTrue(awaitLabel("查看符合查詢",true).performAction(AccessibilityNodeInfo.ACTION_CLICK));awaitLabel("押金收取 $2,000",false);awaitLabel("退還 $500",false);instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);instrumentation.waitForIdleSync();assertTrue(awaitLabel("2026-11-15 · 租金水電",true).performAction(AccessibilityNodeInfo.ACTION_CLICK));awaitLabel("收款明細",false);awaitLabel("完整收款備註",false);instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);instrumentation.waitForIdleSync();awaitLabel("淨流入 $9,500",false);
        listSection(2,2);assertTrue("Six accounts should be visible",awaitLabel("Bank5",false).isVisibleToUser());reviewScreenshot("accounts-list.png");assertTrue(awaitLabel("Bank0",true).performAction(AccessibilityNodeInfo.ACTION_CLICK));awaitLabel("Bank0 流水與對帳",false);awaitLabel("帳面餘額 $9,500",false);instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);instrumentation.waitForIdleSync();assertEquals(beforeReceipts,context.getSharedPreferences("catalog",0).getString("receipts",null));assertEquals(beforeDeposits,context.getSharedPreferences("catalog",0).getString("deposits",null));
    }

    private void adoptStyleActivity(MainActivity old,boolean tech)throws Exception{
        java.lang.reflect.Field field=MainActivity.class.getDeclaredField("techStyle");field.setAccessible(true);long until=SystemClock.uptimeMillis()+10000;
        do{MainActivity[] found={null};instrumentation.runOnMainSync(()->{for(android.app.Activity candidate:androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(androidx.test.runner.lifecycle.Stage.RESUMED))if(candidate instanceof MainActivity&&candidate!=old&&!candidate.isFinishing())try{if(field.getBoolean(candidate)==tech)found[0]=(MainActivity)candidate;}catch(Exception e){throw new RuntimeException(e);}});if(found[0]!=null){activity=found[0];instrumentation.waitForIdleSync();return;}SystemClock.sleep(100);}while(SystemClock.uptimeMillis()<until);throw new AssertionError("Theme activity did not recreate");
    }
    private void switchStyle(boolean tech)throws Exception{
        assertTrue(awaitLabel("設定",true).performAction(AccessibilityNodeInfo.ACTION_CLICK));assertTrue(awaitLabel("介面風格",true).performAction(AccessibilityNodeInfo.ACTION_CLICK));assertTrue(awaitLabel(tech?"科技深色":"暖色經典",true).performAction(AccessibilityNodeInfo.ACTION_CLICK));MainActivity old=activity;assertTrue(awaitLabel("套用風格",true).performAction(AccessibilityNodeInfo.ACTION_CLICK));adoptStyleActivity(old,tech);awaitLabel("介面風格 · "+(tech?"科技深色":"暖色經典"),true);assertTrue(awaitLabel("返回上一頁",true).performAction(AccessibilityNodeInfo.ACTION_CLICK));awaitLabel("暖色帳本",false);
    }
    @Test public void appearanceSwitchPersistsAndPreservesCatalogAndListState()throws Exception{
        Context context=instrumentation.getTargetContext();String expenses="[{\"id\":\"e\",\"date\":\"2026-11-28\",\"accountId\":\"a\",\"category\":\"repair\",\"description\":\"Repair theme test\",\"amount\":9015,\"splits\":[{\"propertyId\":\"p\",\"amount\":9015}]}]";
        context.getSharedPreferences("catalog",0).edit().putString("expenses",expenses).commit();listSection(2,0);java.lang.reflect.Field query=MainActivity.class.getDeclaredField("expenseSearch"),month=MainActivity.class.getDeclaredField("expenseMonth");query.setAccessible(true);month.setAccessible(true);instrumentation.runOnMainSync(()->{try{query.set(activity,"Repair");month.set(activity,"2026-11");}catch(Exception e){throw new RuntimeException(e);}});open("render",new Class<?>[]{});reviewScreenshot("appearance-warm.png");java.util.Map<String,?> before=new java.util.HashMap<>(context.getSharedPreferences("catalog",0).getAll());
        switchStyle(true);assertEquals("tech",context.getSharedPreferences("appearance",0).getString("style",""));assertEquals("Repair",query.get(activity));assertEquals("2026-11",month.get(activity));assertEquals(before,context.getSharedPreferences("catalog",0).getAll());reviewScreenshot("appearance-tech-ledger.png");
        MainActivity old=activity;instrumentation.runOnMainSync(()->activity.recreate());adoptStyleActivity(old,true);awaitLabel("Repair theme test",false);assertEquals("Repair",query.get(activity));assertEquals("2026-11",month.get(activity));
        open("expenseForm",new Class<?>[]{});typeWithKeyboard("項目／備註");reviewScreenshot("appearance-tech-form.png");assertTrue(awaitLabel("取消",true).performAction(AccessibilityNodeInfo.ACTION_CLICK));awaitLabel("放棄尚未儲存的變更？",false);assertTrue(awaitLabel("放棄變更",true).performAction(AccessibilityNodeInfo.ACTION_CLICK));awaitLabel("收支紀錄",false);
        assertTrue(awaitLabel("設定",true).performAction(AccessibilityNodeInfo.ACTION_CLICK));assertTrue(awaitLabel("介面風格",true).performAction(AccessibilityNodeInfo.ACTION_CLICK));assertTrue(awaitLabel("暖色經典",true).performAction(AccessibilityNodeInfo.ACTION_CLICK));assertTrue(awaitLabel("取消",true).performAction(AccessibilityNodeInfo.ACTION_CLICK));assertEquals("tech",context.getSharedPreferences("appearance",0).getString("style",""));awaitLabel("介面風格 · 科技深色",true);assertTrue(awaitLabel("返回上一頁",true).performAction(AccessibilityNodeInfo.ACTION_CLICK));awaitLabel("暖色帳本",false);
        switchStyle(false);assertEquals("warm",context.getSharedPreferences("appearance",0).getString("style",""));assertEquals(before,context.getSharedPreferences("catalog",0).getAll());assertEquals("Repair",query.get(activity));reviewScreenshot("appearance-warm-restored.png");
    }
    @Test public void techStyleCoversMainPagesAndNativeDatePicker()throws Exception{
        Context context=instrumentation.getTargetContext();context.getSharedPreferences("catalog",0).edit().putString("leases",new org.json.JSONArray().put(lease).toString()).commit();switchStyle(true);
        for(int page=0;page<5;page++){listSection(page,0);reviewScreenshot("appearance-tech-page-"+page+".png");}
        listSection(2,0);open("expenseForm",new Class<?>[]{});String day=java.time.LocalDate.now(java.time.ZoneId.of("Asia/Taipei")).toString();assertTrue(awaitLabel(day,true).performAction(AccessibilityNodeInfo.ACTION_CLICK));awaitLabel("選擇實際付款日期",false);reviewScreenshot("appearance-tech-date.png");instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);instrumentation.waitForIdleSync();awaitLabel("付款日期",false);assertTrue(awaitLabel("取消",true).performAction(AccessibilityNodeInfo.ACTION_CLICK));awaitLabel("收支紀錄",false);
        open("leaseLedger",new Class<?>[]{JSONObject.class},lease);assertTrue(awaitLabel("租約更多操作",true).performAction(AccessibilityNodeInfo.ACTION_CLICK));awaitLabel("修改租約",false);reviewScreenshot("appearance-tech-menu.png");instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);instrumentation.waitForIdleSync();awaitLabel("租約更多操作",true);SystemClock.sleep(250);assertTrue(awaitLabel("返回上一頁",true).performAction(AccessibilityNodeInfo.ACTION_CLICK));instrumentation.waitForIdleSync();awaitLabel("暖色帳本",false);
    }


    private void transferMenuOnlyOffersVoid(String screenshot)throws Exception{
        assertTrue(awaitLabel("轉帳更多操作",true).performAction(AccessibilityNodeInfo.ACTION_CLICK));awaitLabel("撤銷",false);
        assertNull("Detail must not offer another detail page",labelled(activeAppRoot(),"查看明細",false));assertNull("Transfers do not support edits",labelled(activeAppRoot(),"修改",false));reviewScreenshot(screenshot);
        tapVisibleLabel("撤銷");awaitLabel("撤銷錯誤紀錄",false);assertTrue(awaitLabel("取消",true).performAction(AccessibilityNodeInfo.ACTION_CLICK));awaitLabel("轉帳更多操作",true);
    }
    @Test public void transfersAppearInIncomeExpenseListAndOverviewWithoutInflatingTotals()throws Exception{
        Context context=instrumentation.getTargetContext();org.json.JSONArray accounts=new org.json.JSONArray(context.getSharedPreferences("catalog",0).getString("accounts","[]"));accounts.put(new JSONObject().put("id","bank").put("name","Test bank").put("type","銀行").put("start","2026-01-01").put("opening",10000).put("propertyId",""));
        org.json.JSONArray transfers=new org.json.JSONArray().put(Bookkeeping.transfer("2026-11-15","bank","a",3000,"提款測試"));
        transfers.put(Bookkeeping.transfer("2026-11-14","a","bank",1000,"存款測試").put("void",true).put("voidReason","重複記錄").put("voidedAt","2026-11-15T00:00:00Z"));
        context.getSharedPreferences("catalog",0).edit().putString("accounts",accounts.toString()).putString("transfers",transfers.toString()).putString("incomes",new org.json.JSONArray().put(Income.create("2026-11-15","bank","利息收入","利息測試",25)).toString()).commit();java.util.Map<String,?> before=new java.util.HashMap<>(context.getSharedPreferences("catalog",0).getAll());
        listSection(2,0);awaitLabel("收入 $25｜支出 $0",false);awaitLabel("2026-11 · 收入 $25／支出 $0",false);awaitLabel("轉帳（不計收支）",false);awaitLabel("Test bank → Test cash",false);reviewScreenshot("ledger-with-transfers.png");
        AccessibilityNodeInfo row=awaitLabel("提款測試",false);while(row!=null&&!row.isClickable())row=row.getParent();assertNotNull(row);assertTrue(row.performAction(AccessibilityNodeInfo.ACTION_CLICK));awaitLabel("轉帳更多操作",true);awaitLabel("Test bank → Test cash",false);transferMenuOnlyOffersVoid("transfer-menu-from-ledger.png");assertTrue(awaitLabel("返回上一頁",true).performAction(AccessibilityNodeInfo.ACTION_CLICK));awaitLabel("收支紀錄",false);
        assertTrue(awaitLabel("開啟收支全貌檢視",true).performAction(AccessibilityNodeInfo.ACTION_CLICK));awaitLabel("提款測試",false);awaitLabel("收入 $25｜支出 $0",false);assertTrue(clickableRow("提款測試").performAction(AccessibilityNodeInfo.ACTION_CLICK));transferMenuOnlyOffersVoid("transfer-menu-from-overview.png");assertTrue(awaitLabel("返回上一頁",true).performAction(AccessibilityNodeInfo.ACTION_CLICK));awaitLabel("收支全貌",false);assertTrue(awaitLabel("返回上一頁",true).performAction(AccessibilityNodeInfo.ACTION_CLICK));awaitLabel("收支紀錄",false);
        assertTrue(awaitLabel("已撤銷／作廢",true).performAction(AccessibilityNodeInfo.ACTION_CLICK));awaitLabel("已撤銷 · 存款測試",false);assertTrue(clickableRow("已撤銷 · 存款測試").performAction(AccessibilityNodeInfo.ACTION_CLICK));awaitLabel("重複記錄",false);assertNull("Voided transfers have no actions",labelled(activeAppRoot(),"轉帳更多操作",true));assertTrue(awaitLabel("返回上一頁",true).performAction(AccessibilityNodeInfo.ACTION_CLICK));
        listSection(2,1);awaitLabel("轉帳 $3,000",false);awaitLabel("2026-11 · 轉帳 $3,000",false);assertTrue(clickableRow("提款測試").performAction(AccessibilityNodeInfo.ACTION_CLICK));transferMenuOnlyOffersVoid("transfer-menu-from-transfers-warm.png");assertTrue(awaitLabel("返回上一頁",true).performAction(AccessibilityNodeInfo.ACTION_CLICK));switchStyle(true);assertTrue(clickableRow("提款測試").performAction(AccessibilityNodeInfo.ACTION_CLICK));transferMenuOnlyOffersVoid("transfer-menu-from-transfers-tech.png");assertTrue(awaitLabel("返回上一頁",true).performAction(AccessibilityNodeInfo.ACTION_CLICK));assertEquals(before,context.getSharedPreferences("catalog",0).getAll());
    }

    @Test public void excludedIncomeAndExpenseCanBeEditedAndKeepCashAndHistory()throws Exception{
        Context context=instrumentation.getTargetContext();String day=java.time.LocalDate.now(java.time.ZoneId.of("Asia/Taipei")).toString();
        JSONObject income=Income.create(day,"a","其他收入","外部轉入測試",3000).put("excludeFromTotals",true),expense=Bookkeeping.expense(day,"a",ExpenseCategories.defaults().getJSONObject(0).getString("id"),"外部轉出測試",1000,new org.json.JSONArray().put(new JSONObject().put("propertyId","p").put("amount",1000))).put("excludeFromTotals",true);
        context.getSharedPreferences("catalog",0).edit().putString("incomes",new org.json.JSONArray().put(income).toString()).putString("expenses",new org.json.JSONArray().put(expense).toString()).commit();
        listSection(2,0);awaitLabel("收入 $0｜支出 $0",false);awaitLabel("外部轉入測試",false);awaitLabel("外部轉出測試",false);awaitLabel("不計收支",false);reviewScreenshot("excluded-warm-list.png");
        switchStyle(true);awaitLabel("不計收支",false);reviewScreenshot("excluded-tech-list.png");
        open("editExpense",new Class<?>[]{JSONObject.class},expense);AccessibilityNodeInfo choice=awaitLabel("不列入收支統計",true);assertTrue(choice.isChecked());assertTrue(choice.performAction(AccessibilityNodeInfo.ACTION_CLICK));assertTrue(awaitLabel("核對",true).performAction(AccessibilityNodeInfo.ACTION_CLICK));awaitLabel("統計：計入收支",false);assertTrue(awaitLabel("確認修改",true).performAction(AccessibilityNodeInfo.ACTION_CLICK));awaitLabel("收支紀錄",false);awaitLabel("收入 $0｜支出 $1,000",false);
        JSONObject savedExpense=new org.json.JSONArray(context.getSharedPreferences("catalog",0).getString("expenses","[]")).getJSONObject(0);assertFalse(savedExpense.getBoolean("excludeFromTotals"));assertTrue(savedExpense.getJSONArray("history").getJSONObject(0).getJSONObject("previous").getBoolean("excludeFromTotals"));
        open("incomeForm",new Class<?>[]{JSONObject.class},income);choice=awaitLabel("不列入收支統計",true);assertTrue(choice.isChecked());reviewScreenshot("excluded-income-form.png");assertTrue(choice.performAction(AccessibilityNodeInfo.ACTION_CLICK));assertTrue(awaitLabel("核對",true).performAction(AccessibilityNodeInfo.ACTION_CLICK));awaitLabel("統計：計入收支",false);assertTrue(awaitLabel("確認入帳",true).performAction(AccessibilityNodeInfo.ACTION_CLICK));awaitLabel("收支紀錄",false);awaitLabel("收入 $3,000｜支出 $1,000",false);
        org.json.JSONArray savedIncome=new org.json.JSONArray(context.getSharedPreferences("catalog",0).getString("incomes","[]"));assertFalse(savedIncome.getJSONObject(0).getBoolean("excludeFromTotals"));assertTrue(savedIncome.getJSONObject(0).getJSONArray("history").getJSONObject(0).getJSONObject("previous").getBoolean("excludeFromTotals"));
        JSONObject account=new org.json.JSONArray(context.getSharedPreferences("catalog",0).getString("accounts","[]")).getJSONObject(0);assertEquals(2000,Bookkeeping.balance(account,day,new org.json.JSONArray(),new org.json.JSONArray().put(savedExpense),new org.json.JSONArray(),new org.json.JSONArray(),new org.json.JSONArray(),savedIncome));
    }

    private void tapVisibleLabel(String label){AccessibilityNodeInfo node=awaitLabel(label,false);android.graphics.Rect bounds=new android.graphics.Rect(),previous=new android.graphics.Rect();node.getBoundsInScreen(bounds);long until=SystemClock.uptimeMillis()+2000;do{previous.set(bounds);SystemClock.sleep(150);if(node.refresh())node.getBoundsInScreen(bounds);if(bounds.equals(previous))break;}while(SystemClock.uptimeMillis()<until);assertFalse("Visible touch target for "+label,bounds.isEmpty());long down=SystemClock.uptimeMillis();instrumentation.sendPointerSync(android.view.MotionEvent.obtain(down,down,android.view.MotionEvent.ACTION_DOWN,bounds.centerX(),bounds.centerY(),0));instrumentation.sendPointerSync(android.view.MotionEvent.obtain(down,SystemClock.uptimeMillis(),android.view.MotionEvent.ACTION_UP,bounds.centerX(),bounds.centerY(),0));instrumentation.waitForIdleSync();}
    private AccessibilityNodeInfo clickableRow(String label){AccessibilityNodeInfo node=awaitLabel(label,false);while(node!=null&&!node.isClickable())node=node.getParent();assertNotNull("Clickable row for "+label,node);return node;}
    @Test public void propertyUnitAndOwnerCardsAreCompactAndPreserveNavigationAndData()throws Exception{
        Context context=instrumentation.getTargetContext();org.json.JSONArray properties=new org.json.JSONArray(),units=new org.json.JSONArray(),leases=new org.json.JSONArray();String today=java.time.LocalDate.now(java.time.ZoneId.of("Asia/Taipei")).toString();
        for(int i=0;i<3;i++)properties.put(new JSONObject().put("id","p"+i).put("name","宜蘭礁溪義興街"+(14+i*2)+"號").put("type","建築物").put("ownerId","o"));
        for(int i=0;i<10;i++){String code=i==0?"1411（1樓店面與雨遮停車空間）":String.valueOf(1420+i);units.put(new JSONObject().put("id","u"+i).put("propertyId","p0").put("code",code).put("type",i==9?"車格":"房間").put("enabled",i!=9));if(i<3)leases.put(new JSONObject(lease.toString()).put("id","l"+i).put("unitId","u"+i).put("unitCodeSnapshot",code).put("tenant","租客"+i).put("start",today).put("end",java.time.LocalDate.parse(today).plusYears(1).toString()));}
        context.getSharedPreferences("catalog",0).edit().putString("properties",properties.toString()).putString("units",units.toString()).putString("leases",leases.toString()).putString("owners",new org.json.JSONArray().put(new JSONObject().put("id","o").put("name","測試房東").put("email","test@gmail.com")).toString()).commit();java.util.Map<String,?> before=new java.util.HashMap<>(context.getSharedPreferences("catalog",0).getAll());float density=context.getResources().getDisplayMetrics().density;
        listSection(3,0);awaitLabel("出租中 3",false);awaitLabel("未出租 6",false);reviewScreenshot("compact-properties-warm.png");android.graphics.Rect bounds=new android.graphics.Rect();AccessibilityNodeInfo row=clickableRow("宜蘭礁溪義興街14號");row.getBoundsInScreen(bounds);assertTrue("Property card should fit within 100dp",bounds.height()/density<=100);assertTrue(row.performAction(AccessibilityNodeInfo.ACTION_CLICK));awaitLabel("出租單位",false);
        row=clickableRow("1411（1樓店面與雨遮停車空間）");row.getBoundsInScreen(bounds);assertTrue("Unit card should fit within 84dp",bounds.height()/density<=84);awaitLabel("房間 · 目前租客：租客0",false);reviewScreenshot("compact-units-warm.png");assertTrue(row.performAction(AccessibilityNodeInfo.ACTION_CLICK));awaitLabel("新增租約",true);awaitLabel("租客0",false);instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);instrumentation.waitForIdleSync();awaitLabel("出租單位",false);
        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);instrumentation.waitForIdleSync();awaitLabel("新增物件",true);switchStyle(true);assertTrue(clickableRow("宜蘭礁溪義興街14號").performAction(AccessibilityNodeInfo.ACTION_CLICK));awaitLabel("出租單位",false);reviewScreenshot("compact-units-tech.png");
        android.content.res.Configuration original=new android.content.res.Configuration(activity.getResources().getConfiguration());try{android.content.res.Configuration large=new android.content.res.Configuration(original);large.fontScale=1.5f;instrumentation.runOnMainSync(()->activity.getResources().updateConfiguration(large,activity.getResources().getDisplayMetrics()));open("render",new Class<?>[]{});awaitLabel("目前租客：租客0",false);reviewScreenshot("compact-units-large-font.png");}finally{instrumentation.runOnMainSync(()->activity.getResources().updateConfiguration(original,activity.getResources().getDisplayMetrics()));}
        listSection(3,1);awaitLabel("測試房東",false);reviewScreenshot("compact-owners-tech.png");assertTrue(awaitLabel("查看歸屬設定說明",true).performAction(AccessibilityNodeInfo.ACTION_CLICK));awaitLabel("未指定的資料不會出現在任何房東雲端報表",false);assertTrue(awaitLabel("知道了",true).performAction(AccessibilityNodeInfo.ACTION_CLICK));awaitLabel("房東與歸屬",false);assertTrue(awaitLabel("此筆紀錄的更多操作",true).performAction(AccessibilityNodeInfo.ACTION_CLICK));tapVisibleLabel("修改房東");awaitField("房東名稱");assertTrue(awaitLabel("取消",true).performAction(AccessibilityNodeInfo.ACTION_CLICK));awaitLabel("房東與歸屬",false);assertEquals(before,context.getSharedPreferences("catalog",0).getAll());
    }

    private void closeSurveyPage()throws Exception{
        AccessibilityNodeInfo root=instrumentation.getUiAutomation().getRootInActiveWindow();
        AccessibilityNodeInfo cancel=labelled(root,"取消",true);
        if(cancel!=null&&cancel.isVisibleToUser())assertTrue(cancel.performAction(AccessibilityNodeInfo.ACTION_CLICK));
        else instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);
        instrumentation.waitForIdleSync();
        AccessibilityNodeInfo discard=labelled(instrumentation.getUiAutomation().getRootInActiveWindow(),"放棄變更",true);
        if(discard!=null){assertTrue(discard.performAction(AccessibilityNodeInfo.ACTION_CLICK));instrumentation.waitForIdleSync();}
        awaitLabel("暖色帳本",false);
    }
    private AccessibilityNodeInfo surveyScrollable(AccessibilityNodeInfo node){
        if(node==null)return null;if(node.isScrollable())return node;
        for(int i=0;i<node.getChildCount();i++){AccessibilityNodeInfo found=surveyScrollable(node.getChild(i));if(found!=null)return found;}return null;
    }
    private void surveyPanel(String style,String method,String expected,Class<?>[] types,Object... args)throws Exception{
        open(method,types,args);awaitLabel(expected,false);reviewScreenshot("survey-"+style+"-"+method+".png");
        AccessibilityNodeInfo scroll=surveyScrollable(instrumentation.getUiAutomation().getRootInActiveWindow());boolean moved=false;
        for(int i=0;scroll!=null&&i<8;i++){if(!scroll.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD))break;moved=true;SystemClock.sleep(350);instrumentation.waitForIdleSync();if(!scroll.refresh())break;}
        if(moved)reviewScreenshot("survey-"+style+"-"+method+"-bottom.png");closeSurveyPage();
    }
    @Test public void remainingListsShowMoreRecordsAndKeepFullNamesAndExplanations()throws Exception{
        Context context=instrumentation.getTargetContext();java.time.LocalDate today=java.time.LocalDate.now(java.time.ZoneId.of("Asia/Taipei"));org.json.JSONArray leases=new org.json.JSONArray(),units=new org.json.JSONArray();
        for(int i=0;i<10;i++){String code="R"+i;units.put(new JSONObject().put("id","u"+i).put("propertyId","p").put("code",code).put("type","房間").put("enabled",true));leases.put(new JSONObject(lease.toString()).put("id","l"+i).put("unitId","u"+i).put("unitCodeSnapshot",code).put("tenant",i==0?"莊念慈／陳夢麟（長姓名與管理備註）":"租客"+i).put("start",today.minusYears(1).toString()).put("end",(i==9?today.plusDays(30):today.minusDays(10-i)).toString()));}
        context.getSharedPreferences("catalog",0).edit().putString("leases",leases.toString()).putString("units",units.toString()).commit();java.util.Map<String,?> before=new java.util.HashMap<>(context.getSharedPreferences("catalog",0).getAll());
        for(boolean tech:new boolean[]{false,true}){
            listSection(4,1);if(tech)switchStyle(true);awaitLabel("R5",false);assertTrue("Six report entries visible",awaitLabel("R5",false).isVisibleToUser());reviewScreenshot("compact-tenant-reports-"+tech+".png");
            android.graphics.Rect bounds=new android.graphics.Rect();clickableRow("R1").getBoundsInScreen(bounds);assertTrue("Two-line card <=76dp",bounds.height()/context.getResources().getDisplayMetrics().density<=76);
            assertTrue(awaitLabel("查看租客專屬報表說明",true).performAction(AccessibilityNodeInfo.ACTION_CLICK));awaitLabel("押金、租期、租金水電與歷史繳費",false);instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);instrumentation.waitForIdleSync();
            open("leaseAlerts",new Class<?>[]{});assertTrue("Six expiry entries visible",awaitLabel("R5",false).isVisibleToUser());awaitLabel("已到期 10 天",false);reviewScreenshot("compact-expiry-"+tech+".png");closeSurveyPage();
            open("taskOverview",new Class<?>[]{});awaitLabel("未完成開單",false);reviewScreenshot("compact-tasks-"+tech+".png");closeSurveyPage();
        }
        assertEquals("Browsing and explanations must not change catalog",before,context.getSharedPreferences("catalog",0).getAll());
    }
    @Test public void surveyAllPageFamiliesInBothStylesWithoutPostingData()throws Exception{
        Context context=instrumentation.getTargetContext();JSONObject unit=new JSONObject("{\"id\":\"u\",\"propertyId\":\"p\",\"code\":\"101\",\"type\":\"房間\",\"enabled\":true}");JSONObject account=new JSONObject("{\"id\":\"a\",\"name\":\"Test cash\",\"type\":\"現金\",\"start\":\"2026-01-01\",\"opening\":0,\"propertyId\":\"\"}");
        context.getSharedPreferences("catalog",0).edit().putString("leases",new org.json.JSONArray().put(lease).toString()).putString("accounts",new org.json.JSONArray().put(account).put(new JSONObject(account.toString()).put("id","b").put("name","Test bank")).toString()).commit();java.util.Map<String,?> before=new java.util.HashMap<>(context.getSharedPreferences("catalog",0).getAll());
        Class<?>[] none=new Class<?>[]{},json=new Class<?>[]{JSONObject.class};
        for(boolean tech:new boolean[]{false,true}){
            listSection(0,0);if(tech)switchStyle(true);String style=tech?"tech":"warm";
            int[] counts={1,2,3,2,3};for(int page=0;page<counts.length;page++)for(int section=0;section<counts[page];section++){listSection(page,section);awaitLabel("暖色帳本",false);reviewScreenshot("survey-"+style+"-main-"+page+"-"+section+".png");}
            listSection(3,0);open("openUnit",json,unit);awaitLabel("新增租約",true);reviewScreenshot("survey-"+style+"-unit.png");instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);instrumentation.waitForIdleSync();instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);instrumentation.waitForIdleSync();listSection(0,0);
            open("leaseLedger",json,lease);for(String tab:new String[]{"概況","帳務","押金／結算","附件"}){assertTrue(awaitLabel(tab,true).performAction(AccessibilityNodeInfo.ACTION_CLICK));instrumentation.waitForIdleSync();reviewScreenshot("survey-"+style+"-lease-"+tab.replace("／","-")+".png");}closeSurveyPage();
            for(String[] panel:new String[][]{{"taskOverview","待辦總覽"},{"leaseAlerts","到期事項"},{"paymentHistory","收款紀錄"},{"depositOverview","押金總覽"},{"settlementOverview","退租結算總覽"},{"accountsDialog","資金帳戶"},{"ownerManager","房東與歸屬"},{"ownerReport","每月總覽"},{"expenseReport","收支報表"},{"settingsScreen","App 版本"},{"categoryManager","支出類別管理"},{"linkReceipts","對應／更正收款帳戶"},{"ledgerOverview","收支全貌"}})surveyPanel(style,panel[0],panel[1],none);
            surveyPanel(style,"tenantReport","租客專屬報表預覽",new Class<?>[]{String.class},"l");
            surveyPanel(style,"accountStatement","Test cash 流水與對帳",json,account);
            for(String[] form:new String[][]{{"addProperty","不動產名稱"},{"accountForm","設定資金帳戶"},{"expenseForm","新增支出"},{"transferForm","資金轉移"},{"googleSyncSettings","Google 同步設定"},{"ledgerExportOptions","匯出收支"}})surveyPanel(style,form[0],form[1],none);
            surveyPanel(style,"addUnit","Test property：出租單位",new Class<?>[]{String.class,String.class},"p","Test property");
            surveyPanel(style,"addLease","新增租約",json,unit);
            surveyPanel(style,"incomeForm","新增收入",json,(Object)null);
            surveyPanel(style,"ownerForm","新增房東",json,(Object)null);
            surveyPanel(style,"categoryEdit","新增支出類別",json,(Object)null);
            surveyPanel(style,"billingForm","建立當月帳單",json,lease);
            surveyPanel(style,"receiptForm","收到租金",json,lease);
            surveyPanel(style,"depositForm","收到押金",new Class<?>[]{JSONObject.class,boolean.class},lease,false);
            surveyPanel(style,"settlementForm","退租",json,lease);
            surveyPanel(style,"meterPanel","電表",json,lease);
            surveyPanel(style,"meterForm","新增抄表紀錄",json,lease);
            surveyPanel(style,"creditReview","未分配收款／退款",json,lease);
            surveyPanel(style,"showArchive","作廢／撤銷歷史",new Class<?>[]{String.class},"l");
            surveyPanel(style,"archiveRecord","作廢誤建租約",new Class<?>[]{String.class,JSONObject.class},"leases",lease);
            surveyPanel(style,"reportLinks","報表連結管理",new Class<?>[]{String.class,String.class},"tenant","l");
            surveyPanel(style,"editOpening","修正期初設定",json,account);
            surveyPanel(style,"reconciliationForm","對帳",new Class<?>[]{JSONObject.class,String.class},account,java.time.LocalDate.now(java.time.ZoneId.of("Asia/Taipei")).toString());
            surveyPanel(style,"leaseForm","修改租約",new Class<?>[]{JSONObject.class,JSONObject.class},unit,lease);
            surveyPanel(style,"voiceEditor","語音",new Class<?>[]{String.class},"");
        }
        assertEquals("Survey does not post or modify any financial data",before,context.getSharedPreferences("catalog",0).getAll());
    }

    @Test public void largeFontFormKeepsInputWidthAndFixedActions()throws Exception{
        android.content.res.Configuration original=new android.content.res.Configuration(activity.getResources().getConfiguration());
        try{
            android.content.res.Configuration large=new android.content.res.Configuration(original);large.fontScale=1.5f;instrumentation.runOnMainSync(()->activity.getResources().updateConfiguration(large,activity.getResources().getDisplayMetrics()));open("render",new Class<?>[]{});
            open("addProperty",new Class<?>[]{});AccessibilityNodeInfo input=awaitField("不動產名稱");android.graphics.Rect bounds=new android.graphics.Rect();input.getBoundsInScreen(bounds);assertTrue("Stacked field keeps full usable width",bounds.width()/activity.getResources().getDisplayMetrics().density>=240);assertTrue(awaitLabel("儲存",true).isVisibleToUser());assertTrue(awaitLabel("取消",true).isVisibleToUser());reviewScreenshot("survey-large-font-property-form.png");closeSurveyPage();
            open("expenseForm",new Class<?>[]{});awaitLabel("核對",true);reviewScreenshot("survey-large-font-expense-form.png");typeWithKeyboard("項目／備註");assertTrue(awaitLabel("核對",true).isVisibleToUser());closeSurveyPage();
        }finally{instrumentation.runOnMainSync(()->activity.getResources().updateConfiguration(original,activity.getResources().getDisplayMetrics()));}
    }

    private android.widget.TextView exactTextView(android.view.View view,String value){
        if(view instanceof android.widget.TextView&&value.equals(((android.widget.TextView)view).getText().toString()))return (android.widget.TextView)view;
        if(view instanceof android.view.ViewGroup){android.view.ViewGroup group=(android.view.ViewGroup)view;for(int i=0;i<group.getChildCount();i++){android.widget.TextView found=exactTextView(group.getChildAt(i),value);if(found!=null)return found;}}return null;
    }
    @Test public void blankTransfersAreCenteredAndNonStatisticalRowsUseDistinctGray()throws Exception{
        Context context=instrumentation.getTargetContext();String day=java.time.LocalDate.now(java.time.ZoneId.of("Asia/Taipei")).toString();
        JSONObject bank=new JSONObject().put("id","b").put("name","Test bank").put("type","銀行").put("start","2026-01-01").put("opening",50000).put("propertyId","");
        JSONObject normal=Bookkeeping.expense(day,"a","repair","一般修繕費",9015,new org.json.JSONArray().put(new JSONObject().put("propertyId","p").put("amount",9015)));
        JSONObject excluded=Bookkeeping.expense(day,"a","repair","不計收支測試",423,new org.json.JSONArray().put(new JSONObject().put("propertyId","p").put("amount",423))).put("excludeFromTotals",true);
        context.getSharedPreferences("catalog",0).edit().putString("accounts",new org.json.JSONArray(context.getSharedPreferences("catalog",0).getString("accounts","[]")).put(bank).toString()).putString("expenses",new org.json.JSONArray().put(normal).put(excluded).toString()).putString("transfers",new org.json.JSONArray().put(Bookkeeping.transfer(day,"b","a",4000,"")).toString()).commit();java.util.Map<String,?> before=new java.util.HashMap<>(context.getSharedPreferences("catalog",0).getAll());
        java.lang.reflect.Field bodyField=MainActivity.class.getDeclaredField("body");bodyField.setAccessible(true);
        for(boolean tech:new boolean[]{false,true}){
            listSection(2,0);if(tech)switchStyle(true);awaitLabel("一般修繕費",false);reviewScreenshot("muted-centered-ledger-"+tech+".png");
            Throwable[] failure={null};instrumentation.runOnMainSync(()->{try{
                android.view.View root=(android.view.View)bodyField.get(activity);android.widget.TextView amount=exactTextView(root,"$4,000"),ordinary=exactTextView(root,"$9,015"),omitted=exactTextView(root,"$423");assertNotNull(amount);assertNotNull(ordinary);assertNotNull(omitted);
                android.widget.LinearLayout row=(android.widget.LinearLayout)amount.getParent(),labels=(android.widget.LinearLayout)row.getChildAt(0);assertEquals(android.view.View.GONE,labels.getChildAt(0).getVisibility());android.widget.TextView detail=(android.widget.TextView)labels.getChildAt(1);int[] a=new int[2],d=new int[2];amount.getLocationInWindow(a);detail.getLocationInWindow(d);assertTrue("Transfer text and amount centered together",Math.abs((a[1]+amount.getHeight()/2.0)-(d[1]+detail.getHeight()/2.0))<=context.getResources().getDisplayMetrics().density*1.5);
                int gray=AppAppearance.color(tech,AppAppearance.Role.LEDGER_MUTED);assertEquals(gray,amount.getCurrentTextColor());assertEquals(gray,detail.getCurrentTextColor());assertEquals(gray,omitted.getCurrentTextColor());assertNotEquals(gray,ordinary.getCurrentTextColor());assertTrue(amount.getTypeface()==null||!amount.getTypeface().isBold());
            }catch(Throwable e){failure[0]=e;}});if(failure[0]!=null)throw new AssertionError(failure[0]);
            open("ledgerOverview",new Class<?>[]{});reviewScreenshot("muted-centered-overview-"+tech+".png");closeSurveyPage();listSection(2,1);awaitLabel("轉帳（不計收支）",false);reviewScreenshot("muted-centered-transfers-"+tech+".png");
        }
        assertEquals(before,context.getSharedPreferences("catalog",0).getAll());
    }

}
