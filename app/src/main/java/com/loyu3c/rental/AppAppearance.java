package com.loyu3c.rental;

/** Named UI colors and a compatibility bridge for the existing warm interface.
 * No image pixels, report colors, ledger values, or sync data pass through here. */
final class AppAppearance {
    static final String WARM="warm",TECH="tech";
    enum Role {BACKGROUND,SURFACE,RAISED,SELECTED,TEXT,SECONDARY,ACCENT,PRIMARY,BORDER,DANGER,WARNING,SUCCESS,MUTED,LEDGER_MUTED }
    private static final int[][] COLORS={
        {0xFFF8F4ED,0xFF09121F},
        {0xFFFFFCF7,0xFF132238},
        {0xFFEDE5D9,0xFF101D2F},
        {0xFFE8D5BB,0xFF123C59},
        {0xFF533C28,0xFFE5EFFA},
        {0xFF70695C,0xFFA9BBD1},
        {0xFF64432B,0xFF65DEFF},
        {0xFF704D32,0xFF165BA8},
        {0xFFE4D8C8,0xFF2B405C},
        {0xFFA04133,0xFFFF969D},
        {0xFF89530F,0xFFFFD179},
        {0xFF36704E,0xFF72E4AA},
        {0xFF7E7B75,0xFF9EACC1},
        {0xFF97938D,0xFF7F90A6}
    };
    static String normalize(String value){return TECH.equals(value)?TECH:WARM;}
    static String label(String value){return TECH.equals(normalize(value))?"科技深色":"暖色經典";}
    static int color(boolean tech,Role role){return COLORS[role.ordinal()][tech?1:0];}
    static int radius(boolean tech,int warm){return tech?Math.min(warm,8):warm;}
    static int legacyColor(boolean tech,int warm){
        if(!tech)return warm;
        // Existing warm press feedback keeps its alpha but uses the cyan accent.
        if((warm>>>24)!=255&&(warm&0xFFFFFF)==0x704D32)return (warm&0xFF000000)|(color(true,Role.ACCENT)&0xFFFFFF);
        switch(warm){
            case 0xFFF8F4ED:
                return color(true,Role.BACKGROUND);
            case 0xFFFFFCF7:
                return color(true,Role.SURFACE);
            case 0xFFEDE5D9:
            case 0xFFFAF7F2:
            case 0xFFEFEDE9:
                return color(true,Role.RAISED);
            case 0xFFE8D5BB:
            case 0xFFEEE2D3:
                return color(true,Role.SELECTED);
            case 0xFF533C28:
            case 0xFF4D3927:
            case 0xFF5A3D25:
                return color(true,Role.TEXT);
            case 0xFF70695C:
            case 0xFF736657:
            case 0xFF73706A:
            case 0xFF444444:
                return color(true,Role.SECONDARY);
            case 0xFF64432B:
            case 0xFF684627:
                return color(true,Role.ACCENT);
            case 0xFF704D32:
                return color(true,Role.PRIMARY);
            case 0xFFE4D8C8:
            case 0xFFEDE3D6:
            case 0xFFDFD2C2:
            case 0xFFDDDAD3:
            case 0xFFE7DED1:
                return color(true,Role.BORDER);
            case 0xFFA04133:
                return color(true,Role.DANGER);
            case 0xFF89530F:
                return color(true,Role.WARNING);
            case 0xFF36704E:
                return color(true,Role.SUCCESS);
            case 0xFF7E7B75:
            case 0xFF6E6B65:
            case 0xFF70706A:
            case 0xFF888888:
                return color(true,Role.MUTED);
            case 0xFFE3C6BD:return 0xFF754151; // danger outline
            case 0xFFEBDDCA:return 0x3365DEFF; // neutral touch feedback
            case 0xFF9D9E9A:return 0xFF63738B; // inactive occupancy indicator
            case 0xFFE0E1DD:return 0xFF8390A2;
            default:return warm; // green occupancy fill, transparent/white masks and photos stay semantic
        }
    }
}
