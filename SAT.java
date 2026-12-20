import javax.imageio.ImageIO;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.border.LineBorder;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.plaf.FontUIResource;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import javax.swing.table.JTableHeader;
import javax.swing.table.TableColumn;
import javax.swing.text.JTextComponent;
import java.awt.*;
import java.awt.event.*;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.List;

/**
 * Student Academic Tracker - Desktop edition with Instructor Portal.
 * Java Swing + MySQL (JDBC). Needs mysql-connector-j.jar on the classpath.
 *
 * Roles
 *   Student    : subjects + custom weights, tasks/scores, midterm/final grade computation, dashboard.
 *   Instructor : sees every student, posts/edits/deletes official grades (they show up in the student's records).
 *
 * Text size: every font, row height and fixed-size panel follows the window size.
 * Make the window bigger and the text grows; make it smaller and the text shrinks.
 */
public class SAT extends JFrame {

    // ===== Colors / constants =====
    static final Color NAVY = new Color(25, 38, 84), BG = new Color(238, 243, 250), CARD = Color.WHITE,
            FIELD = new Color(244, 247, 252), LINE = new Color(210, 220, 236), BLUE = new Color(59, 130, 246),
            TEXT = new Color(24, 30, 48), MUTED = new Color(105, 115, 135), GREEN = new Color(34, 160, 90),
            RED = new Color(226, 69, 66), AMBER = new Color(224, 140, 20), SOFT = new Color(190, 205, 235);
    static final int PASS = 75;                              // passing mark (%)
    static final String INSTRUCTOR_CODE = "INSTR-2026";      // needed to REGISTER an instructor account
    static final String[] TERMS = {"Midterm", "Final"};
    static final DateTimeFormatter MD = DateTimeFormatter.ofPattern("MMM d, yyyy");

    // ===== MySQL settings: change these to match your MySQL =====
    static final String DB_URL = "jdbc:mysql://localhost:3306/sat_portal_db?createDatabaseIfNotExist=true&useSSL=false&allowPublicKeyRetrieval=true";
    static final String DB_USER = "sat_user", DB_PASS = "sat1234";

    // ===== Text scaling =====
    /** Current UI scale. 1.0 = the original small text. It is recomputed from the window size. */
    static float scale = 1.3f;

    static Font font(int style, int size) { return new Font("SansSerif", style, size).deriveFont(size * scale); }

    static int sc(int v) { return Math.round(v * scale); }

    /** Window 1000 x 600 gives 1.0 before the minimum clamp, so the text is never smaller than 1.2x the original. */
    static float computeScale(int w, int h) { return Math.max(1.2f, Math.min(2.6f, Math.min(w / 1000f, h / 600f))); }

    static void applyUIDefaults() {
        Font plain = font(Font.PLAIN, 13), bold = font(Font.BOLD, 12);
        for (String k : new String[]{"Label.font", "RadioButton.font", "CheckBox.font", "ComboBox.font", "TextField.font",
                "PasswordField.font", "TextArea.font", "Table.font", "TableHeader.font", "List.font", "ToolTip.font",
                "OptionPane.messageFont"})
            UIManager.put(k, new FontUIResource(plain));
        for (String k : new String[]{"Button.font", "ToggleButton.font", "OptionPane.buttonFont"})
            UIManager.put(k, new FontUIResource(bold));
    }

    /** Sets a preferred size that grows with the scale. w and h are the size at scale 1.0. */
    static <T extends JComponent> T size(T c, int w, int h) {
        c.setPreferredSize(new Dimension(sc(w), sc(h)));
        c.putClientProperty("bp", new float[]{w, h});
        return c;
    }

    /** Caps the height (width stays unlimited). h is the height at scale 1.0. */
    static void maxH(JComponent c, int h) {
        c.setMaximumSize(new Dimension(Integer.MAX_VALUE, sc(h)));
        c.putClientProperty("bm", (float) h);
    }

    /** Walks the whole window and rescales fonts, fixed sizes and table rows. */
    static void rescale(Component c, float os, float ns) {
        if (c instanceof JComponent) {
            JComponent j = (JComponent) c;
            Font f = j.getFont();
            if (f != null) {
                Float base = (Float) j.getClientProperty("bf");
                if (base == null) { base = f.getSize2D() / os; j.putClientProperty("bf", base); }
                j.setFont(f.deriveFont(base * ns));
            }
            float[] bp = (float[]) j.getClientProperty("bp");
            if (bp != null) j.setPreferredSize(new Dimension(Math.round(bp[0] * ns), Math.round(bp[1] * ns)));
            Float bm = (Float) j.getClientProperty("bm");
            if (bm != null) j.setMaximumSize(new Dimension(Integer.MAX_VALUE, Math.round(bm * ns)));
            if (j instanceof JTable) {
                Float br = (Float) j.getClientProperty("br");
                if (br != null) ((JTable) j).setRowHeight(Math.round(br * ns));
                scheduleFit((JTable) j);
            }
        }
        if (c instanceof Container) for (Component k : ((Container) c).getComponents()) rescale(k, os, ns);
    }

    // ===== Logo (embedded in this file, so no image file is needed) =====
    static final String LOGO_B64 = ""
            + "iVBORw0KGgoAAAANSUhEUgAAAJsAAACOCAYAAAAmenqkAAAeuElEQVR4Ae3AA6AkWZbG8f937o3IzKdyS2Oubdu2bdu2bdu2bWmMnpZKr54yMy"
            + "Lu+Xa3anqmhztr1S+46qr/fAAEV131nw+A4Kqr/vMBEFx11X8+AIKrrvrPB0Bw1VX/+QAIrrrqPx8AwVVX/ecDILjqqv98AARXXfWfD4Dgqqv+"
            + "8wEQXHXVfz4Agquu+s8HQHDVVf/5AAiuuuo/HwDBVVf95wMguOqq/3wABFdd9Z8PgOCqq/7zARBcddV/PgCCq676zwdAcNVV//kACK666j8fAM"
            + "FVV/3nA6ByFU+5/eBhLZFV6/f8zD98tercYzaefNvBI7paV23K7Td+1Rt+1LmOqnH/zV/r4V927Yn+kKteVABUrmLwYsOK1sz8sDzo4ZM2jreQ"
            + "x43h9LpNjlp0yduv0ZVpt+PgVkqXXPWvAUDw/9Th4HI0OpajlQo1WDSYZ2ytHYvRmtNihzG2NJYFoyMzerr5ydW6cfyOiz7NVS8qAMT/M7/x54"
            + "dv1WD2c3+0+1kjXSxm8wu//1e3vlyUeTe0iL2DRp1tgzqGYaB0ME1LtjZ6mNZ4OuKak8eWylZe6+Wv+902DNu91gdv9RonP+0lHtr/CVc9PwBU"
            + "/p8pXa5rKS2VgcrmYdMWs53ZwWqi9hto1mgWJonaY0OpwWqYCIIoHW0+W7RxTavddYJqjwezWd3nqhcEgMr/I3/49+vXmZAbUWpdHK6HbnvIum"
            + "jMaUxUzcADUMHBFQkEppJAMyyHnq50EN0hRa7S4bpp/sQ7/XCwHnVjPJmrHggA8X/QT//a3R98sF4eU9e33/yr3fez5kMbOz/59qNHDlkX/Wyb"
            + "c7tH9LNNXIP1lCgTqYIrEOAAJWgAJgAgiAhsMWUy7wuFFTEdcXqrG5zLIbrkYTfNntLT8LTUO73xgz+hqq0qcf7lX+LE4/j/CYDK/0Hnl1s3T/"
            + "XYrNbFai8XDzKzPFq3bqiLvmXHpDljJm0ICoVaOiKgNTAiDJhnSlIAgVTIJtqUlH5OS2hO+lI5zNrXstUrJi5Ni4duz2eKfmgrbx+vtINe0QOP"
            + "4/8nACr/h+wPjqnR/cwfcb4l2yuz7XIsU6XfH8ZuOQ1M0wjDSL/osSDdyNYAgABxhbhCQQogAEMY9ZCsyYQSMCEORtOrUrPHdXtzLByOI5EzZo"
            + "qyi1jx/xcA4n+5b/m5O7/4sG2f6Lp68Wf/8MLH7O6PWq1bV7oFip79w4nFfIO0OTw4oO97Higt/nWSBwoJSUgiSnB4sM/G5gaSSA8o1vRdocsZ"
            + "p3c2s/fYFrPV9EFvdfxdXvelFz/D/w8ABP/LTW3sLY6V2m8dHK6j1jJsbJ4kPWeYCpnmaHnEcnmEJFo2/iOljW1sM40TXd+TmbTWcIr5fItxDe"
            + "upsV6vTG2HR+ujVZ31h3/8pPUr/eE/7L88//cBUPlfbrHYPteV7ZiSY4pFzZjVw8MVjp7WGrVUWjYkUbvKf4a0CUASgWgtCYlSK+uVWcy3ydE4"
            + "5mU5rI8XdxfHjM1QP85m/ZL/+wAQ/0t89088/pOntnU8Y15+7Dfu+kD33ttftfnReuN0o8cRWJAKEogQSYArEIR5vtLiXyd5YULigQIBEA7CIB"
            + "J5jZhAEzlNPPj6xb2zeUu33e5j3+mh71h88PhXfsmb7uH/DgAq/0scxXU3rPL4I226i9O4M05tJ7qekYkrgiRJAJLE/PcLnAEEdtAAOUEFSDCU"
            + "Uri4Xly7PRdN24zl2JboHw3cw/8dAAT/g+2vHQeDY3ft2bpseUnrW8eszoOWjWwGkhQkkFRwxfTgnqQHAgj+q8mgDHAP7kmCFDgSK7HAgph1jK"
            + "WyP1aa5iyTa8ey6IfmABjT4n8/AMT/EHdesMaJa3/0dy5+2XIo19V+sf/Lf3bxbSiLPFyutDw80DRNzLueYZiY9ZusVgOUigFHBcAEAA4RPFs4"
            + "eX7S4l8neWFCAkAGXME9EECCJiBBCSQAy+WabjYjOjFNSxaL4HB/lxd/xIOWZCw8HfH+b3rqI4LVsrA8eItXOfUj/O8DQOV/gNt3vbMa2HLQNb"
            + "YXx09UHy25PscNxqHF+hBaWxBFDAlUWLdA3QLbCDBXKAyAMABh/p2S5xS8cALASlCCByCABCUAkNyvX/SAcTNFHcM6mfcnufPug8UNZ3bou80c"
            + "U6e3NhdPzmHuc0de2FhQTm/qkP8dABD/Df70ietX/ak/uPTFja52fdz3m39xz1vVMl+JWVzaXfZojl2YEkxgG4cAsHhO2QBIcUWIBwrzQqXFC5"
            + "c8p+CFCYkrkiuCK5LnJ20eKMxlBaEwzoEaoGjIa265+eQlyXWclptv+kqnvp7VeqPzuHyTVz/zhQ+6ttzF/0wAVP4L/eWTDroSZVOlHJVImXpt"
            + "1I3tKFu01BxXximY2oQkolYgsAASi+eR4jmE+T+hYSpQup42jeTYqKVw7/nDYyePLdbEzIqNY6WqeVzTVVb8zwVA5b9QlNlLWCWNat/1l6amxT"
            + "hlHYZCVxeU2mGN1L4nE8ZxQgUiAgvSBiAk/ucLIPn3GKYGQ6PWoHQL2rTm1OkbGMajWXiyQq32G7vSdNiI7p6LPu6kXn9K5/ifBQDxn+QP//ru"
            + "1xmZ1WHSxo//ztkvLrOto8c/fXqZo/1Bjso65qymhlsSDiRhi8yCCe4niRSgBCAknlPy75EWL1zynIIXJihcpuQ5Jf9aMtgGEpSEARKUQCLDos"
            + "4IDZw5UQ7JlXO53nipR27/6aybBufe6j3f/OEfXmjrh91y/Db++wBQ+U9yad2fcdlsKj1T192wbPKRR/Xbc9aDmXKiMQATkGCAwGrcLwGF+P/K"
            + "ggTCAQ6SBALMMwX7o+hKx8pbm103ESVZxfxRLShi/9zgzc0upqfy3wuA4D9JXZy8ONFrbOx0pd+P6KOUjjZBmxrTsEJMEIYQjaRpIGMiY03GGj"
            + "QCyf8vAQQQQABBKkgFqUqqkvQkPUmlqz2SmNKsB5Oa4VI3VMo6y7yN0uZA9+gn3e2b+e8DgPh3+vU/Of/Oa2/0k0r9up+54zuWo5jPtseL53Y7"
            + "GiwWCy5eOiTrjHGCWVmAg0kjLXgWO7kiebYgqFwRAITEc0r+PdLihUueU/DCBIXLlDyn5EUTPFCzeU7BFYEMJWAaj5jPCuNqSctk0XdEnWhtxd"
            + "bxDXJs1Em8+ENveHoM7fisrsePfs+dV3vodfUp/NcAoPLvlBGRKtGVbk2Lcasu8mB/msk7tEwOlqKbH6dZhJJsBhoQyDyLCJ6/4IHS5jmJ/1zB"
            + "v0bSuMw8F/GiMQ8knltyRYKgGVQr45RQ5xQlA0ATSAxRWbWRzbrBKtuZTsPY13FdSmn81wEg+PfqFkcq3TCZeSkb03pazMwOig3UbYNmjE1MYz"
            + "JNSQpSXBYGCCCAAAIIIIAAgqueWwIJJJBAApAKUkESJEFSaaqsBpPRoW6T88uNrVHzfnI9HCa2bruv3cB/DQDEi+i3fv9pbzOyuRhZlG//qTu/"
            + "/WjKzK4fbjs77IzZs7m5zTgY0ZEEtrhME7aBBoAUPFAquOpfI3nhkvuVAi6NbJBDpbon1ytmvejqwEZ/wEs9tP6Zh0uFbPFJ7/+ybzarefcN1y"
            + "zMfywAKi+ioRybj7m1mKKfLsaNfWwG5/fH+UpHbO3ssJ5GRk9IIAMYSLAJGlf912sNbBHq6bsFzkJfNxjbSJkF+9OMOw4Xr3DN8Rv3cn00TPTx"
            + "kGtk/uMBUHkRaXFyt01MU7I5xsSUG8y258QwcjQtkUEd2A258UB2cD+Zq/5LBADFBbIwkUAy2WSdGKeJ4pF+51puvfv8zo2nZk8bTP/U+7wdUB"
            + "5yjXb5jwOAeD7uu+iNSWx88rfd/rRh1aZS+wt/85SLD1OdQ7/J2fOX2No5RgK2AJC5zDZhnoMc3C/Mc0gFV/1rJC9cckUAECrgIBUA2I1UgiaC"
            + "pLeRk2k90c8CvObYTvCaL3vi59rUjnellmuOdXcMU+64uW5vb15arZabfeH8h73VsXfnRQNA5flwti2ptC6Loytjy9LPupNMrkyDWMy3aDkhCT"
            + "kIB/ezAxkguF84ueo/R5jLUjxfKUBJOLnMjWKAAILJCRl0GxvUWnAu2V8esM7+QZJ7T22xGrQ9tW7HJg6XSrxoqfGJvOgAqDwfQbZUaV3XbeZq"
            + "nG303T1en4dYsFpN1FllGiccQhQsIUOokBb3Cwk5MQDJFcFV/zHCwf3CXJbiMgvsJBAQpCDMZWGeJUmIxG1gykZXBmppMC6HxcbG0XC0nlZjv9"
            + "kcC+g2mCIzx8PFYm5edABUno8zp/rzAH/99PHV5DpmEi/1sO591lOcdPQbv/IXe295MM6Yb29xz327jNOIKNhmWg5EBF2pCEMY3LANgCRwAMEV"
            + "5qp/jQAgDDgIBw+UkVhJKrHBmBKmizk0MBPKxsa8J1lz0803UGSOz5fL13/ZjW/t1W4vHo8e+5D5b0VhPeTW/LO/666/LdHXg4MltRSmNu7U6m"
            + "t3l54dX2jNvwyAygsxrJa3993GLTViWC1Xt0yURT8vu/MqZt04tGmXNhz12KACKUoVysRu2KAwEEQI2+Dgqv84qSQcAKQSC1JgAlURAdka6/Wa"
            + "qmB1cMjGvLJerdjcKBzr947auC6eGItnF9eroxOVqe+iX5YSd5fCiegXuV7D5s5pxmmkTCPRNRDmRQNA5YXou/qQNrW5S/Qmp76Le8KrfbdDXP"
            + "q+lG4504oxxTA2ujqjqxVTaQ1s4QRRIIRIEJfZjSvEVf96KUATAMkVFqTABABOIyWrYUVPZbbYJhYQrNhYFKQ1tenOEm22MVsMbstlX9slt1HD"
            + "2DbVeEidxeEwTH1XF0xtYr0aaW1NyRY2wYsGAPFvsLv0LBMh8vG38wqT6YeJrR/97dWXTq3bOloN9fHPGK/LFmQ2WktsI4lSIG3shm1SwVX/Fg"
            + "lAyDQMQAoguF84OX5ii2kY2Jlv8jovO/vDMFljuuvtXqt+ehHjI6/RrQDryTGrSp6Pt/vCs0e4X7SEaWhMbaR2je//5Os3ji+05F8GQPBvcHyh"
            + "9clNrU5uaCgMyta6Ghy18ehYV122NxdLpSm1oA4mlqCB9XCIwkACAQRX/VsFEDg6nIX5fIOeSmfRNehTdAldmmPzBW04okCrPbaWmyEGZzvLM8"
            + "2qkhfAttPGadLGNmkjXmQAVP6dYrroGf3QMrQVdz9lGi70Gxtb9818382l22lHo2rzUZnPtxmmFYoZNAFgGySu+rerCprXtLWZVktmfRDKbOM6"
            + "ZmX0pg/O5+ogO7LbidVfkSNT23eOD4nH3Lh5yIsmASAAcz+DeNEAUPl3esUXu+4PeLbf4pl2j1wUsG5sfO/vTV88jjz4x37j7jcdx4mIoLUKDs"
            + "D8X2ZeOPFvE+aKcWSjiFPHF2zOO8/j6Bkf+NY3f8K8576q9fDqj53/Mc/0G1/Ds3wCL7ogsvFAATT+FQAI/pMc31A7Nle7ZlP7wzBeJ7fDeR/0"
            + "XSMiCSciCfNMCSSQ3M9KrMRKrOT/vgQSSCCB5H5hCCfhJDwBE8GEopEe2ezX65IHF7INddFzSR4icin+45jnJV40AFT+C2xNeSFm9UKbkkzY2Y"
            + "rh4oVlX6NjbIFtuhlkJkkQEutphGIiCpIICRkgsE04AUib5xRc5uAyJf8tHFwmSPFMCQBKCgIgzGWSsM39XIxT4EIYajSmNhBOUAJJCqJ2TMOI"
            + "ylZO67o935j14zBs9d10CY9/zX8MAyiMbWzjFAbxogFA/Df5rX/wax0suc7B1tf/+IVvWCzmuniw7o/WJi2mTPYP9ona40xIYRupACCJB5KCK4"
            + "LLHFym5L+FAwArSfEcgsRO5AQlYbANJFWFKIEKRHRkE/N+TjDRzwov9uCNsyXacjHXfR/y5t27zDouOCkPOqWz/Cd5+y84d6m57thivWq0NlJq"
            + "4wc/7fqdEwvt8y8DoPLfJNph15fFahjdL2Zl5lbY6eNwtTzYHFYrtna2mZami0LLyjANTK0xn3dYXJYEzgIESfIclPy3UnKZkiCB4DIHEAQBSj"
            + "qtkRKAgggnbg0PDfsQASeOXZ97yzFWqyVTxsE0TfOYpmOFU+MtJ3SB/2S2g/s5wAE0xIsMgMp/k9d6ya1f59m+j2d68j1+UILGZOcnf2v8oqRb"
            + "rNdsPvGO9uLDMGm5GvtlUpIAggsXj/ifTAYIACB4FgdBsthYEBqQIZw89PrjF2az3q/46P5ndrZ4al+49MavyLeHtsaW1GNzDTzTN3wk/1XE8y"
            + "deNABU/od5xHV6xjPudZF5cMlhYxyHE7NaDtrq0hClm3aO9/v7545O7B+saz/fEhpIBaGCJGyTNji4TMl/Gwd2oSAAMhuQSIEiiQj2jw44eXyb"
            + "yMHzWU8/yyWsN/tZP47jcA0caWd2Ys0VA/8NZCIAGwJIB8G/CgCV/4EedK3a0+5cDye6e/96VXLDlDaLS2dm883V0eC+TO3k9rxvg/eCaFFKj1"
            + "OMU1LLnFCQ5n+EQoE0JaDrgtYaUUa6rhA1acPI1mw8zPFIZVq13v1dmdPWwidunXVtzz6a+G+WdpEAB9hA418JgMr/UA+9cXY78DE80+5hW0iR"
            + "hvYPT1+/6tjUpbr49b/dffcWG4vWPPvzJw5veLh3NLt0iEKVhhH/fcJQBS0HShUPuaG/WLs46mbaf5XHdj85Kz4szNqrvdixn+oKK9HqI2/sng"
            + "bwHfxPEsHzJ140AAT/SxzfLMtjG1of39A0ZW5FKGvxeLjKR2dyvITquB7ntetVg8sk8d9KicKYEUUj0daU4+ZyGG8B9wp3rXFi3muvFg2Qhf+B"
            + "JJnnEODgXwGAyv8SF468I4HBf/bEaavvqrJRF9Q9rVtzlOhDq8OROQBKIPjvJo/M+gCPyC2Lwm1aH43jfEuOrpaNtrfkQfOePbuv/A9kWxL/Hg"
            + "BU/gf4wK85f7bv6sWW6motExLr9aFns8U4TkPJlv6U77ygTAu1wdZ81ncjZn3u7HhtEc5oWh6O8ywdkEDw3y9JmyIIw96RZ1HazJi/e1p7kzHH"
            + "Tbesf/f07q2F+tay/4hvOToYx6lPu8xn5Wg9HrgKl1I0Tbn5yo/qf7YU1mEfvsvrnvxU/gtIMs+feNEAUPkfIEqsHPV4EsePxlacjcXmsfHo6C"
            + "jn8349tnVsbCym5dGRh6Hl9tb2NGUjm6ch2QpFnSZiSiACCCBBgPlvZXFZEiRBuAJmGMvNyO5Kx3po8wDVWmMc8qQdtes6jtYDSWUSVDrGtmYV"
            + "W69OG/c2Y/gL/vcAoPI/QDrWULqkdqWfs1qNLIeYqW5ysFovImbjaoys/dZQak5ja9l188m01vXF6b4WJJUBE6Qgxf8AATaWQWAqJkmEShdyhQ"
            + "qzRSkytDQNiNKxbobSIWYIkwTpQtTatzEWY46b/O8BQOV/gN/604sPm81mALSWXKbk2bLjihkkzxZAAGACgGQkBVYADRH8d0mBCHCCCxd2D0gl"
            + "kNx38ZBnUfL8hKE4CSdyEFpR4yGPyOmI8PAQ4H35L1CgIXWWKAIjCkJgXjQAVP4HSPekewBMcpl5puQFSfE8UvyPkwruZ4IHSvEcUjxLNWDAEE"
            + "4SSPeUMlmZA/97AFD5HyCVpBKAFM8leEFSvACJzHMwz5/4z2WCZwswpAAlz0+YZ0oAUgFACiqBBa1NKnbhfw8AKv8ThLC4LMUL5+DZEnOFeKDg"
            + "RSGevzDPV4r/AEEYMKR4NiXPLRWEgwQCSK4ICYH53wOAyv8ApVYAbAPiRWElACJ5tgAAB+EKJBkTkCAuk3kO4eA5OAgAkueUXBE8UIrn5OA5RH"
            + "KZgysSmcsCQMll5rJU8twsSEBcITAg/otkukgmbTKNbdLmXwGAyv8AJQLbpA2If70EAkggCPMsYUglMs8UPFAKwjyHBBD/ohQvnBIQlynBgcyz"
            + "yGDxIrHAgAyAJcz/HgBU/gewTdr8a4jnFE4ggARBeAIgScIBQIrnK8VlBlDyLEqeVyLzAgRB8ixOhHggB89H8i9JQTGXyW4hJf97AFD5HyBt/m"
            + "MkAJAgLgueLQzJc0ol9xNg8WxKnpsMiGcJ82wOgmdLAInLHEACwXNK/jUCkDHifxMAKv+XKGltoNYOAev1kq4UIgq1FiKC1WqFSqGUQpQAwIBt"
            + "bJM2iUk37ATANpCEQSrcrxBECZxmahNhQAWANjWmhCjBrF9AgXFsOMwDhcS/gQHzvwcAlf8rlEBy8tQJ5vOeIuO2wc1ntnaN1NXathbeDanVyn"
            + "Bsk3sjaCHGvuOSYCqVoxNb3BbBWtBKMNlEmrIe2UrTpemXa05nsjhcc0M2ZlMyO1xxrDXXqbnuHebxTJc08bTbLvWlW+AUy2FkebQkFfy7OBtk"
            + "8l9HPB824kUDQOV/kJBI86JxgJLnoGSa1vTVkxRKNausDsMRihYlaLXUEqENKbYRk6HJTCU4KqafRnZCjCEGgiFNtR3T6OOteWHTTWufSTMfR5"
            + "/MdG9ntqn1rWW2aVqPY1tN2YQrs3k5GSoM04g8gpIwzybxnIJ/SYSS/0JNlBDYYEEKQoAwLxoAKv8jBPYEKuDgMiXPljyLkvsFE8GEmAgm5PW6"
            + "DJdWdZhf7LtqctU2s7sTtxpj6TZm5VKkI0Jth/52oYabZ8RBWJOsadNxTqg5UUWDbdkZxV5a1LG1OdkOJSjmHooEpuX6FpwTReO6rU6n2xClnw"
            + "4ot2T2pU2t93q92RO9FZEqFQfyDCtIAoAwQPBAGQkktkkuM2D++5kXDQCV/wGCGRMmFXT9nJaN9IDdiAiiBBGNiEIYHvWgrXNTG9nox923eJWT"
            + "31bI5Sym/Rd7cP87Icbjm5wLkZnUk1s64r/Rub22qYhmw/l9XzOlekP3m3+1++Fj9tfPu43xZ3/70jvSVx+O1n3n9ogQ47IRUdG8AqbZiAkF2A"
            + "rxX0o8P0a8aACo/A9hJwBHyyPmXaVEY2xL0qILZ7T98z1N0Vrd4vRT28xbymV0bTqotKFD68rJdZUPT27OV1wx8N+ssl7iYgMdYwqmKYkZZy+q"
            + "VXrtLE/2F29bw6qEdVSmW6I7Xi4ul1V1AzOSGEjsBhhksM1/N2FeNABU/gdIJaGkSHSLwupon+2dGQ99yIM43L+QD79u/buf/R4v/va9OJLprj"
            + "2hPZ7pe/mf7fjORvJsd/Bsn86zfTzP9Lt/v3yd5TQ/8Vk/eMf3DK1urVdmvR6xJ0QSJAgJkv8iBlJgQQoMpMC8yACo/A9gN5yGbCxmgfoJjwPz"
            + "ybunz3QXlcN8UblwZlsGlvwfFl6zMZufw+tWa08/K5QpWQ4j4RE5URIZFP73ACD4HyEBHCSFgT4GNOxzYjHd2bHORZlWOeUO/w90oaGNudjQxr"
            + "EYCwt59PqILieOb24SJJDOVOV/DwAq/wNEAcA10Pu+9Q1fvWC6VMPDu7x298VFypZWCZn/B17pxY79AVeo2UpTP+prN/7sjot+qZ3tOTABEKHk"
            + "v5t5UQEQ/A9Qq+hrzVKhs/cM/bg62ilSApSQ+X+oSO5CYzK/8eTO5lgDwkmRBuzkv4p5/kTyogGg8j/AXGvQxAZrz9q5fWmIvnLEVVcs79jbmf"
            + "V3JO67OrtmnLJzGwr/RTJHugLGBI1UI5jAvKgAqPwP8J6ve+onx6lppz944nu80TVfzlXP4Zs/5UEP45l+5LcufvkYm2e2Ot35LfzXeLEHbf39"
            + "0TR/8a6rHB1NrFYr2nhwMKssedEAUPkfYBxXO13XTx4POq56oUqs9jP62TQMhf8i8oSHg0zm0daHdAJFZgjzogGg8j9BDIfZbEvmqhdqo8+7Ds"
            + "ZDE2r8F+nqtDfvyyX7kPlM/Xp1tN5Y9AcG86IBQPwPcDS4k/Ci08RV/+Mcrr1oySKN07QQa6A7vqEDXjQAiKuu+s8HQHDVVf/5AAiuuuo/HwDB"
            + "VVf95wOg8j/AanK0pGbStudqXPV/DQCV/wE+/lsu3T1NR9Px7uITgNfjqhfoW3/51q/db/Prtufz+z7w9Y5/OP87AFD5H2AYjw43ZvNQMnHVC3"
            + "V0NJ6a+uPXL9eT+N8DgOB/gIhuaOlV1PmSq16o0m06W3esK/Oe/z0AqPwP8PS79LBax3W2duP3/cq9nz629fGucvAeb3jLZ3MVH/pVT3h6r9hT"
            + "7dd37862V2O7/qAw438PACr/A6yHtHNaDVPd2fPJFxvadKpndS9XXTbGNWeIsnO4nDY2S69FnS4AI/97AFD5H8BF3ZizU1FMQkPDuLHY3OOqy6"
            + "R+0dp6vbUx29/qposhZd/XNf97ACCuuuo/HwDBVVf95wMguOqq/3wABFdd9Z8PgOCqq/7zARBcddV/PgCCq676zwdAcNVV//kACK666j8fAMFV"
            + "V/3nAyC46qr/fAAEV131nw+A4Kqr/vMBEFx11X8+AIKrrvrPB0Bw1VX/+QAIrrrqPx8AwVVX/ecDILjqqv98AARXXfWfD4Dgqqv+8wEQXHXVfz"
            + "4Agquu+s8HQHDVVf/5AAiuuuo/HwDBVVf95wMguOqq/3wABFdd9Z8PgOCqq/7zARBcddV/PgCCq676zwfAPwLcCqvDGg0I3QAAAABJRU5ErkJg"
            + "gg==";

    static BufferedImage logo = loadLogo();

    static BufferedImage loadLogo() {
        try { return ImageIO.read(new ByteArrayInputStream(Base64.getDecoder().decode(LOGO_B64))); } catch (Exception e) { return null; }
    }

    // =====================================================================
    //  MODEL
    // =====================================================================
    static class Comp {
        String name, group;   // group: "L" = lecture, "B" = lab
        int w;                // weight inside its group

        Comp(String name, String group, int w) { this.name = name; this.group = group; this.w = w; }
    }

    static class Subject {
        String code = "", name = "";
        int lec = 67;         // lecture %, lab = 100 - lec
        List<Comp> comps = new ArrayList<>();

        public String toString() { return code + " - " + name; }
    }

    static class Task {
        String subject = "", title = "", type = "", term = "Midterm", priority = "Medium", notes = "", postedBy = "";
        LocalDate due = LocalDate.now();
        int total;
        double score = -1;

        boolean done() { return score >= 0; }

        boolean byInstructor() { return !postedBy.isEmpty(); }

        String status() { return done() ? "Completed" : due.isBefore(LocalDate.now()) ? "Overdue" : "Pending"; }
    }

    /** Everything that belongs to one student + the grade computation. */
    static class Data {
        String[] profile = {"", "", "", "1st Year", "1st Semester"};   // id, name, course, year, semester
        boolean numeric = true;       // show 1.00 - 5.00 grade
        boolean thirds = false;       // false: Midterm 50% + Final 50%   true: Midterm 1/3 + Final 2/3
        final List<Subject> subjects = new ArrayList<>();
        final List<Task> tasks = new ArrayList<>();

        double compAvg(Subject s, Comp c, String term) {
            double sc = 0, tot = 0;
            for (Task t : tasks)
                if (t.subject.equals(s.code) && t.type.equals(c.name) && t.term.equals(term) && t.done()) { sc += t.score; tot += t.total; }
            return tot > 0 ? sc / tot * 100 : Double.NaN;
        }

        /** Grade of one term: component averages weighted inside their group, then Lecture% / Lab%. */
        double termGrade(Subject s, String term) {
            double n = 0, d = 0;
            for (String g : new String[]{"L", "B"}) {
                double wg = g.equals("L") ? s.lec : 100 - s.lec, num = 0, den = 0;
                for (Comp c : s.comps) {
                    if (!c.group.equals(g)) continue;
                    double a = compAvg(s, c, term);
                    if (!Double.isNaN(a)) { num += a * c.w; den += c.w; }
                }
                if (den > 0) { n += num / den * wg; d += wg; }
            }
            return d == 0 ? Double.NaN : n / d;
        }

        /** Final subject grade = Midterm x wM + Final x wF (only the term that has scores if the other is empty). */
        double grade(Subject s) {
            double m = termGrade(s, "Midterm"), f = termGrade(s, "Final"), wm = thirds ? 1.0 / 3 : 0.5;
            if (Double.isNaN(m) && Double.isNaN(f)) return Double.NaN;
            if (Double.isNaN(m)) return f;
            if (Double.isNaN(f)) return m;
            return m * wm + f * (1 - wm);
        }

        double gwa() {
            double sum = 0;
            int n = 0;
            for (Subject s : subjects) { double g = grade(s); if (!Double.isNaN(g)) { sum += g; n++; } }
            return n == 0 ? Double.NaN : sum / n;
        }

        String honor() {
            double g = gwa();
            if (Double.isNaN(g)) return "No grades yet";
            boolean fail = false;
            for (Subject s : subjects) { double v = grade(s); if (!Double.isNaN(v) && v < PASS) fail = true; }
            if (fail || g < PASS) return "Failed";
            return g >= 90 ? "Dean's Lister" : "Passed";
        }
    }

    // =====================================================================
    //  STATE
    // =====================================================================
    Connection db;
    String user, role;            // logged-in account; role = "student" or "instructor"
    Data d;                       // student's own data
    Data sel;                     // instructor: the student currently opened
    String selUser;
    boolean adjusting;            // guards table/combo listeners while refilling
    int gradeSel = 0;
    final Timer resizeTimer;

    final CardLayout screens = new CardLayout(), pages = new CardLayout();
    final JPanel root = new JPanel(screens), pagePanel = new JPanel(pages), navBox = col();
    final List<NavBtn> navButtons = new ArrayList<>();
    final JLabel userLabel = lbl("", 14, Font.BOLD, Color.WHITE), roleLabel = lbl("", 12, Font.PLAIN, SOFT);
    final Btn syncBtn = new Btn("Sync from database", new Color(40, 56, 112), Color.WHITE);

    // login
    final JTextField loginUser = field();
    final JPasswordField loginPass = new JPasswordField(), loginCode = new JPasswordField();
    final JComboBox<String> loginRole = combo(new JComboBox<>(new String[]{"Student", "Instructor"}));
    final JLabel codeLabel = lbl("Instructor access code (required to register)", 12, Font.BOLD, TEXT);

    // student pages
    final Page homeBody = new Page(), gradeBody = new Page();
    final DefaultTableModel subjModel = model("Code", "Subject", "Weights", "Tasks", "Midterm", "Final", "Grade", "Status");
    final DefaultTableModel taskModel = model("Task", "Subject", "Type", "Term", "Due", "Score", "%", "Status", "Source");
    final DefaultTableModel dayModel = model("Task", "Subject", "Type", "Score", "Status");
    JTable subjTable, taskTable;
    final List<Subject> shownSubjects = new ArrayList<>();
    final List<Task> shownTasks = new ArrayList<>();
    final JTextField subjSearch = field(), taskSearch = field();
    final JComboBox<String> cbFilter = combo(new JComboBox<>(new String[]{"All", "Pending", "Completed", "Overdue"}));
    final JTextField pId = field(), pName = field(), pCourse = field();
    final JComboBox<String> pYear = combo(new JComboBox<>(new String[]{"1st Year", "2nd Year", "3rd Year", "4th Year", "5th Year"})),
            pSem = combo(new JComboBox<>(new String[]{"1st Semester", "2nd Semester", "Summer"}));
    final JCheckBox numBox = new JCheckBox("Show numerical grade (1.00 - 5.00 scale)", true);
    final JRadioButton pHalf = new JRadioButton("Midterm 50% + Final 50%"), pThird = new JRadioButton("Midterm 1/3 + Final 2/3");
    final JLabel dayTitle = lbl("Tasks", 15, Font.BOLD, TEXT), monthLabel = lbl("", 17, Font.BOLD, TEXT);
    CalendarGrid calendar;

    // instructor pages
    final Page instBody = new Page();
    final List<Object[]> roster = new ArrayList<>();       // {user, id, name, course, gwa, honor, Data}
    final List<Object[]> shownRoster = new ArrayList<>();
    final DefaultTableModel rosterModel = model("Student ID", "Name", "Course", "GWA");
    final JTextField rosterSearch = field();
    JTable rosterTable, recTable;
    final DefaultTableModel recModel = model("Title", "Component", "Term", "Date", "Score", "%", "Posted by");
    final List<Task> shownRecs = new ArrayList<>();
    final JComboBox<Subject> cbRecSubject = combo(new JComboBox<>());
    final JLabel recHeader = lbl("Select a student from the list", 17, Font.BOLD, TEXT),
            recSummary = lbl(" ", 13, Font.BOLD, BLUE);

    // =====================================================================
    //  FRAME
    // =====================================================================
    SAT(int w, int h) {
        super("Student Academic Tracker");
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setSize(w, h);
        setMinimumSize(new Dimension(1000, 640));
        setLocationRelativeTo(null);
        if (logo != null) setIconImage(logo);
        setContentPane(root);
        root.add(buildLogin(), "login");
        root.add(buildApp(), "app");
        pagePanel.setOpaque(false);
        resizeTimer = new Timer(120, e -> applyScale(computeScale(getWidth(), getHeight())));
        resizeTimer.setRepeats(false);
        addComponentListener(new ComponentAdapter() {
            public void componentResized(ComponentEvent e) { resizeTimer.restart(); }
        });
    }

    /** Called after the window is resized: all text and fixed-size parts follow the new scale. */
    void applyScale(float ns) {
        float os = scale;
        if (Math.abs(ns - os) < 0.02f) return;
        rescale(getContentPane(), os, ns);
        scale = ns;
        applyUIDefaults();
        getContentPane().revalidate();
        getContentPane().repaint();
    }

    JPanel buildLogin() {
        JPanel page = new JPanel(new GridLayout(1, 2));
        JPanel left = new JPanel(new GridBagLayout()) {
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g;
                g2.setPaint(new GradientPaint(0, 0, NAVY, getWidth(), getHeight(), BLUE));
                g2.fillRect(0, 0, getWidth(), getHeight());
            }
        };
        JPanel brand = col();
        brand.add(new LogoBadge(150));
        brand.add(Box.createVerticalStrut(24));
        brand.add(lbl("<html><div style='text-align:center'>Student Academic<br>Tracker</div></html>", 32, Font.BOLD, Color.WHITE));
        brand.add(Box.createVerticalStrut(10));
        brand.add(lbl("Tasks, scores and grades in one place.", 16, Font.PLAIN, SOFT));
        for (Component c : brand.getComponents()) {
            ((JComponent) c).setAlignmentX(0.5f);
            if (c instanceof JLabel) ((JLabel) c).setHorizontalAlignment(SwingConstants.CENTER);
        }
        left.add(brand);

        JPanel right = new JPanel(new GridBagLayout());
        right.setBackground(BG);
        JPanel box = new JPanel() {
            public Dimension getPreferredSize() { return new Dimension(sc(340), super.getPreferredSize().height); }
        };
        box.setLayout(new BoxLayout(box, BoxLayout.Y_AXIS));
        box.setOpaque(false);
        Btn login = new Btn("Login", BLUE, Color.WHITE), register = new Btn("Register", Color.WHITE, BLUE);
        JPanel buttons = new JPanel(new GridLayout(1, 2, 10, 0));
        buttons.setOpaque(false);
        buttons.add(login);
        buttons.add(register);
        style(loginPass);
        style(loginCode);
        codeLabel.setVisible(false);
        loginCode.setVisible(false);
        put(box, lbl("Welcome", 28, Font.BOLD, TEXT), 2);
        put(box, lbl("Sign in to continue", 14, Font.PLAIN, MUTED), 18);
        put(box, lbl("Role", 13, Font.BOLD, TEXT), 3);
        put(box, loginRole, 10);
        put(box, lbl("Username", 13, Font.BOLD, TEXT), 3);
        put(box, loginUser, 10);
        put(box, lbl("Password", 13, Font.BOLD, TEXT), 3);
        put(box, loginPass, 10);
        put(box, codeLabel, 3);
        put(box, loginCode, 14);
        put(box, buttons, 0);
        right.add(box);
        page.add(left);
        page.add(right);
        loginRole.addActionListener(e -> {
            boolean inst = loginRole.getSelectedIndex() == 1;
            codeLabel.setVisible(inst);
            loginCode.setVisible(inst);
            box.revalidate();
        });
        login.addActionListener(e -> login());
        register.addActionListener(e -> register());
        loginPass.addActionListener(e -> login());
        loginUser.addActionListener(e -> loginPass.requestFocus());
        return page;
    }

    JPanel buildApp() {
        JPanel app = new JPanel(new BorderLayout());
        JPanel side = new JPanel(new BorderLayout());
        side.setBackground(NAVY);
        size(side, 240, 0);
        JPanel top = col();
        top.setBorder(new EmptyBorder(24, 20, 18, 20));
        JPanel brand = new JPanel(new BorderLayout(12, 0));
        brand.setOpaque(false);
        brand.add(new LogoBadge(56), BorderLayout.WEST);
        brand.add(lbl("<html>Student Academic<br>Tracker</html>", 15, Font.BOLD, Color.WHITE));
        put(top, brand, 20);
        navBox.setBorder(new EmptyBorder(0, 12, 0, 12));
        JPanel foot = col();
        foot.setBorder(new EmptyBorder(14, 20, 20, 20));
        Btn out = new Btn("Logout", RED, Color.WHITE);
        put(foot, userLabel, 2);
        put(foot, roleLabel, 12);
        put(foot, syncBtn, 8);
        put(foot, out, 0);
        syncBtn.addActionListener(e -> {
            if (d == null) return;
            d = loadData(user);
            fillProfileFields();
            rebuildStudent();
            message("Data reloaded from the database (includes grades posted by your instructors).");
        });
        out.addActionListener(e -> logout());
        JPanel upper = new JPanel(new BorderLayout());
        upper.setOpaque(false);
        upper.add(top, BorderLayout.NORTH);
        upper.add(navBox, BorderLayout.CENTER);
        side.add(upper, BorderLayout.CENTER);
        side.add(foot, BorderLayout.SOUTH);
        app.add(side, BorderLayout.WEST);
        pagePanel.setBackground(BG);
        pagePanel.setOpaque(true);
        app.add(pagePanel, BorderLayout.CENTER);
        return app;
    }

    NavBtn nav(String text, String card) {
        NavBtn b = new NavBtn(text);
        b.setActionCommand(card);
        b.addActionListener(e -> showPage(card));
        navButtons.add(b);
        navBox.add(b);
        navBox.add(Box.createVerticalStrut(4));
        return b;
    }

    void showPage(String card) {
        pages.show(pagePanel, card);
        for (NavBtn b : navButtons) b.set(b.getActionCommand().equals(card));
    }

    // =====================================================================
    //  LOGIN / REGISTER
    // =====================================================================
    void login() {
        String u = loginUser.getText().trim().toLowerCase(), p = new String(loginPass.getPassword());
        if (u.isEmpty() || p.isEmpty()) { message("Please enter your username and password."); return; }
        String[] rec;
        try { rec = findUser(u); } catch (SQLException e) { dbError(e); return; }
        if (rec == null || !rec[0].equals(hash(p))) {
            message("Wrong username or password.");
            loginPass.setText("");
            return;
        }
        String chosen = ((String) loginRole.getSelectedItem()).toLowerCase();
        if (!rec[1].equals(chosen)) {
            message("This account is registered as " + rec[1] + ". Please choose it in the Role box.");
            return;
        }
        user = u;
        role = rec[1];
        startSession();
        loginPass.setText("");
        loginCode.setText("");
    }

    void register() {
        String u = loginUser.getText().trim().toLowerCase(), p = new String(loginPass.getPassword());
        boolean inst = loginRole.getSelectedIndex() == 1;
        if (u.isEmpty() || p.isEmpty()) message("Please enter a username and a password.");
        else if (!u.matches("[a-z0-9]+")) message("Username can only have letters and numbers.");
        else if (u.length() > 30) message("Username is limited to 30 characters.");
        else if (p.length() < 4) message("Password must be at least 4 characters.");
        else if (inst && !new String(loginCode.getPassword()).equals(INSTRUCTOR_CODE)) message("Invalid instructor access code.");
        else {
            try {
                if (findUser(u) != null) { message("That username is already taken."); return; }
                run("INSERT INTO users (username, password_hash, role) VALUES (?, ?, ?)", u, hash(p), inst ? "instructor" : "student");
                message("Account created. You can login now.");
                loginPass.setText("");
                loginCode.setText("");
            } catch (SQLException e) {
                dbError(e);
            }
        }
    }

    void logout() {
        if (JOptionPane.showConfirmDialog(this, "Do you want to logout?", "Logout", JOptionPane.YES_NO_OPTION) == JOptionPane.YES_OPTION) {
            loginUser.setText("");
            user = null;
            d = null;
            sel = null;
            selUser = null;
            screens.show(root, "login");
        }
    }

    void startSession() {
        navButtons.clear();
        navBox.removeAll();
        pagePanel.removeAll();
        if (role.equals("student")) {
            d = loadData(user);
            buildStudent();
            fillProfileFields();
            rebuildStudent();
            showPage("home");
        } else {
            sel = null;
            selUser = null;
            buildInstructor();
            refreshInstructor();
            showPage("idash");
        }
        syncBtn.setVisible(role.equals("student"));
        userLabel.setText(user);
        roleLabel.setText(role.equals("student") ? "Student account" : "Instructor account");
        navBox.revalidate();
        navBox.repaint();
        screens.show(root, "app");
    }

    // =====================================================================
    //  STUDENT SIDE
    // =====================================================================
    void buildStudent() {
        nav("Dashboard", "home");
        nav("Subjects", "subjects");
        nav("Tasks", "tasks");
        nav("Calendar", "calendar");
        nav("Grades", "grades");
        nav("Profile", "profile");
        calendar = new CalendarGrid();
        pagePanel.add(scroll(homeBody), "home");
        pagePanel.add(buildSubjects(), "subjects");
        pagePanel.add(buildTasks(), "tasks");
        pagePanel.add(buildCalendar(), "calendar");
        pagePanel.add(scroll(gradeBody), "grades");
        pagePanel.add(buildProfile(), "profile");
    }

    void rebuildStudent() {
        avatarRefresh();
        rebuildHome();
        rebuildSubjects();
        rebuildTasks();
        rebuildDay();
        rebuildGrades();
    }

    void refreshStudent() {
        saveData(user, d);
        rebuildStudent();
    }

    void avatarRefresh() { userLabel.setText(d.profile[1].isEmpty() ? user : d.profile[1]); }

    // ---------- Dashboard ----------
    void rebuildHome() {
        homeBody.removeAll();
        String nm = d.profile[1].isEmpty() ? user : d.profile[1];
        put(homeBody, heading("Welcome back, " + nm, "A summary of your tasks and grades."), 16);
        long done = d.tasks.stream().filter(Task::done).count(), pend = d.tasks.size() - done;
        long over = d.tasks.stream().filter(t -> t.status().equals("Overdue")).count();
        double g = d.gwa();
        String honor = d.honor();
        JPanel tiles = new JPanel(new GridLayout(1, 4, 14, 0));
        tiles.setOpaque(false);
        tiles.add(tile("" + pend, BLUE, "Pending tasks"));
        tiles.add(tile("" + over, over > 0 ? RED : GREEN, "Overdue tasks"));
        tiles.add(tile(Double.isNaN(g) ? "-" : String.format("%.1f%%", g), BLUE, "GWA"));
        tiles.add(tile(honor, honorColor(honor), "Honor status"));
        put(homeBody, tiles, 16);

        JPanel mid = new JPanel(new GridLayout(1, 2, 14, 0));
        mid.setOpaque(false);
        size(mid, 100, 290);
        DefaultTableModel um = model("Task", "Subject", "Due", "Status");
        for (Task t : sorted(d.tasks)) if (!t.done() && um.getRowCount() < 8) um.addRow(new Object[]{t.title, t.subject, t.due.format(MD), t.status()});
        mid.add(titledCard("Upcoming tasks", tableScroll(um)));
        mid.add(titledCard("Average by subject", chartOf(d)));
        put(homeBody, mid, 16);

        DefaultTableModel pm = model("Subject", "Task", "Term", "Date", "Score", "Posted by");
        for (Task t : sorted(d.tasks)) if (t.byInstructor())
            pm.addRow(new Object[]{t.subject, t.title, t.term, t.due.format(MD), num(t.score) + "/" + t.total, t.postedBy});
        Card posted = titledCard("Grades posted by your instructors", tableScroll(pm));
        size(posted, 100, 230);
        put(homeBody, posted, 0);
        end(homeBody);
    }

    // ---------- Subjects ----------
    JComponent buildSubjects() {
        JPanel page = new JPanel(new BorderLayout(0, 12));
        page.setOpaque(false);
        page.setBorder(new EmptyBorder(22, 26, 22, 26));
        page.add(heading("Subjects", "Add subjects and set your own grading weights (each group must total 100%)."), BorderLayout.NORTH);
        Btn add = new Btn("+ Add Subject", BLUE, Color.WHITE), edit = new Btn("Edit / Weights", Color.WHITE, BLUE), del = new Btn("Delete", Color.WHITE, RED);
        size(subjSearch, 240, 36);
        subjTable = table(subjModel);
        Card card = new Card(CARD, 16);
        card.setLayout(new BorderLayout(0, 10));
        card.setBorder(new EmptyBorder(14, 14, 14, 14));
        card.add(toolbar(lbl("Search", 13, Font.BOLD, TEXT), subjSearch, add, edit, del), BorderLayout.NORTH);
        card.add(plainScroll(subjTable));
        page.add(card);
        add.addActionListener(e -> editSubject(null));
        edit.addActionListener(e -> { Subject s = selectedSubject(); if (s != null) editSubject(s); });
        del.addActionListener(e -> { Subject s = selectedSubject(); if (s != null) deleteSubject(s); });
        subjTable.addMouseListener(new MouseAdapter() {
            public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2) { Subject s = selectedSubject(); if (s != null) editSubject(s); }
            }
        });
        onChange(subjSearch, this::rebuildSubjects);
        return page;
    }

    Subject selectedSubject() {
        int r = subjTable.getSelectedRow();
        if (r < 0) { message("Please select a subject first."); return null; }
        return shownSubjects.get(r);
    }

    void rebuildSubjects() {
        subjModel.setRowCount(0);
        shownSubjects.clear();
        String q = subjSearch.getText().trim().toLowerCase();
        for (Subject s : d.subjects) {
            if (!(s.code + s.name).toLowerCase().contains(q)) continue;
            long n = d.tasks.stream().filter(t -> t.subject.equals(s.code)).count();
            double g = d.grade(s);
            shownSubjects.add(s);
            subjModel.addRow(new Object[]{s.code, s.name, "Lec " + s.lec + "% / Lab " + (100 - s.lec) + "%", n,
                    pc(d.termGrade(s, "Midterm")), pc(d.termGrade(s, "Final")), show(g, d.numeric), status(g)});
        }
    }

    void deleteSubject(Subject s) {
        if (JOptionPane.showConfirmDialog(this, "Delete " + s.name + " and all its tasks (including grades posted by instructors)?",
                "Delete", JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) return;
        d.tasks.removeIf(k -> k.subject.equals(s.code));
        d.subjects.remove(s);
        sql("DELETE FROM tasks WHERE username = ? AND subject_code = ?", user, s.code);
        refreshStudent();
    }

    /** Add (s == null) or edit a subject: code, name, lecture/lab split and every grading component weight. */
    void editSubject(Subject s) {
        boolean isNew = s == null;
        Subject x = isNew ? new Subject() : s;
        if (isNew) x.comps = defaults();
        JTextField code = field(), name = field(), lec = field();
        code.setText(x.code);
        name.setText(x.name);
        lec.setText("" + x.lec);
        DefaultTableModel m = new DefaultTableModel(new String[]{"Grading component", "Group", "Weight %"}, 0);
        for (Comp c : x.comps) m.addRow(new Object[]{c.name, c.group.equals("L") ? "Lecture" : "Lab", c.w});
        JTable t = new JTable(m);
        t.setRowHeight(sc(28));
        t.putClientProperty("terminateEditOnFocusLost", true);
        t.getColumnModel().getColumn(1).setCellEditor(new DefaultCellEditor(new JComboBox<>(new String[]{"Lecture", "Lab"})));
        JScrollPane sp = new JScrollPane(t);
        sp.setPreferredSize(new Dimension(sc(520), sc(220)));
        Btn plus = new Btn("+ Row", BLUE, Color.WHITE), minus = new Btn("- Row", Color.WHITE, RED);
        plus.addActionListener(e -> m.addRow(new Object[]{"", "Lecture", 0}));
        minus.addActionListener(e -> { if (t.getSelectedRow() >= 0) m.removeRow(t.getSelectedRow()); });
        JPanel top = new JPanel(new GridLayout(3, 2, 8, 8));
        top.add(new JLabel("Subject code"));
        top.add(code);
        top.add(new JLabel("Subject name"));
        top.add(name);
        top.add(new JLabel("Lecture %  (Lab = 100 - Lecture)"));
        top.add(lec);
        JPanel btns = new JPanel(new FlowLayout(FlowLayout.LEFT));
        btns.add(plus);
        btns.add(minus);
        JPanel p = new JPanel(new BorderLayout(0, 8));
        p.add(top, BorderLayout.NORTH);
        p.add(sp);
        p.add(btns, BorderLayout.SOUTH);

        while (true) {
            int r = JOptionPane.showConfirmDialog(this, p, isNew ? "Add Subject" : "Edit Subject & Weights", JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
            if (r != JOptionPane.OK_OPTION) return;
            if (t.isEditing()) t.getCellEditor().stopCellEditing();
            String c = clean(code.getText().trim()), n = clean(name.getText().trim());
            List<Comp> list = new ArrayList<>();
            int[] sum = new int[2];
            int lv = -1;
            String err = null;
            try { lv = Integer.parseInt(lec.getText().trim()); } catch (NumberFormatException e) { }
            if (c.isEmpty() || n.isEmpty()) err = "Please enter a subject code and name.";
            else if (c.length() > 15 || n.length() > 60) err = "Code is limited to 15 characters and name to 60.";
            else if (d.subjects.stream().anyMatch(o -> o != x && o.code.equalsIgnoreCase(c))) err = "That subject code already exists.";
            else if (lv < 0 || lv > 100) err = "Lecture % must be a whole number from 0 to 100.";
            else for (int i = 0; i < m.getRowCount() && err == null; i++) {
                    String cn = clean(String.valueOf(m.getValueAt(i, 0))).replace(":", " ").replace(";", " ").trim();
                    String g = String.valueOf(m.getValueAt(i, 1)).equals("Lab") ? "B" : "L";
                    int w = 0;
                    try { w = Integer.parseInt(String.valueOf(m.getValueAt(i, 2)).trim()); } catch (NumberFormatException e) { }
                    if (cn.isEmpty() || w < 1 || w > 100) err = "Every component needs a name and a weight from 1 to 100.";
                    else if (list.stream().anyMatch(o -> o.name.equalsIgnoreCase(cn))) err = "Component names must be different.";
                    else { list.add(new Comp(cn, g, w)); sum[g.equals("L") ? 0 : 1] += w; }
                }
            if (err == null && list.isEmpty()) err = "Add at least one grading component.";
            if (err == null && sum[0] != 0 && sum[0] != 100) err = "Lecture weights must total 100% (now " + sum[0] + "%).";
            if (err == null && sum[1] != 0 && sum[1] != 100) err = "Lab weights must total 100% (now " + sum[1] + "%).";
            if (err != null) { message(err); continue; }
            String old = x.code;
            x.code = c;
            x.name = n;
            x.lec = lv;
            x.comps = list;
            if (!isNew && !old.equals(c)) {
                d.tasks.stream().filter(k -> k.subject.equals(old)).forEach(k -> k.subject = c);
                sql("UPDATE tasks SET subject_code = ? WHERE username = ? AND subject_code = ?", c, user, old);
            }
            if (isNew) d.subjects.add(x);
            refreshStudent();
            return;
        }
    }

    static List<Comp> defaults() {
        String[][] r = {{"Class Performance", "L", "10"}, {"Quizzes", "L", "40"}, {"Major Exams", "L", "30"},
                {"PIT / Projects", "L", "20"}, {"Lab Exercises / Reports", "B", "30"}, {"Lab Major Exams", "B", "40"},
                {"Hands-on Exercises", "B", "30"}};
        List<Comp> list = new ArrayList<>();
        for (String[] a : r) list.add(new Comp(a[0], a[1], Integer.parseInt(a[2])));
        return list;
    }

    // ---------- Tasks ----------
    JComponent buildTasks() {
        JPanel page = new JPanel(new BorderLayout(0, 12));
        page.setOpaque(false);
        page.setBorder(new EmptyBorder(22, 26, 22, 26));
        page.add(heading("My Tasks", "Quizzes, PITs, exams and more. Grades posted by instructors are read-only."), BorderLayout.NORTH);
        Btn add = new Btn("+ Add Task", BLUE, Color.WHITE), edit = new Btn("Edit / Enter Score", Color.WHITE, BLUE), del = new Btn("Delete", Color.WHITE, RED);
        size(taskSearch, 200, 36);
        taskTable = table(taskModel);
        Card card = new Card(CARD, 16);
        card.setLayout(new BorderLayout(0, 10));
        card.setBorder(new EmptyBorder(14, 14, 14, 14));
        card.add(toolbar(lbl("Show", 13, Font.BOLD, TEXT), cbFilter, lbl("Search", 13, Font.BOLD, TEXT), taskSearch, add, edit, del), BorderLayout.NORTH);
        card.add(plainScroll(taskTable));
        page.add(card);
        add.addActionListener(e -> addTask());
        edit.addActionListener(e -> editTask());
        del.addActionListener(e -> deleteTask());
        taskTable.addMouseListener(new MouseAdapter() {
            public void mouseClicked(MouseEvent e) { if (e.getClickCount() == 2) editTask(); }
        });
        cbFilter.addActionListener(e -> rebuildTasks());
        onChange(taskSearch, this::rebuildTasks);
        return page;
    }

    void rebuildTasks() {
        taskModel.setRowCount(0);
        shownTasks.clear();
        String f = (String) cbFilter.getSelectedItem(), q = taskSearch.getText().trim().toLowerCase();
        for (Task t : sorted(d.tasks)) {
            if (!f.equals("All") && !f.equals(t.status())) continue;
            if (!(t.title + t.subject + t.type).toLowerCase().contains(q)) continue;
            shownTasks.add(t);
            taskModel.addRow(taskRow(t));
        }
    }

    Object[] taskRow(Task t) {
        return new Object[]{t.title, t.subject, t.type, t.term, t.due.format(MD),
                t.done() ? num(t.score) + "/" + t.total : "-", t.done() ? String.format("%.1f%%", t.score * 100 / t.total) : "-",
                t.status(), t.byInstructor() ? "Instructor (" + t.postedBy + ")" : "You"};
    }

    Task selectedTask() {
        int r = taskTable.getSelectedRow();
        if (r < 0) { message("Please select a task first."); return null; }
        return shownTasks.get(r);
    }

    void addTask() {
        if (d.subjects.isEmpty()) { message("Please add a subject first."); showPage("subjects"); return; }
        Task t = taskDialog(d, null, false, null);
        if (t != null) { d.tasks.add(t); refreshStudent(); }
    }

    void editTask() {
        Task t = selectedTask();
        if (t == null) return;
        if (t.byInstructor()) { message("This grade was posted by your instructor and cannot be changed."); return; }
        Task n = taskDialog(d, t, false, null);
        if (n != null) { d.tasks.set(d.tasks.indexOf(t), n); refreshStudent(); }
    }

    void deleteTask() {
        Task t = selectedTask();
        if (t == null) return;
        if (t.byInstructor()) { message("This grade was posted by your instructor and cannot be deleted."); return; }
        if (JOptionPane.showConfirmDialog(this, "Delete this task?", "Delete", JOptionPane.YES_NO_OPTION) == JOptionPane.YES_OPTION) {
            d.tasks.remove(t);
            refreshStudent();
        }
    }

    /**
     * Task / grade form used by both roles.
     * inst == false : student adds or edits their own task (score optional).
     * inst == true  : instructor posts a grade (score required); the task is stamped with the instructor's username.
     * Returns a NEW Task, or null if cancelled.
     */
    Task taskDialog(Data data, Task old, boolean inst, Subject pre) {
        JComboBox<Subject> cs = new JComboBox<>(data.subjects.toArray(new Subject[0]));
        JComboBox<String> ct = new JComboBox<>(), cterm = new JComboBox<>(TERMS), cpri = new JComboBox<>(new String[]{"Low", "Medium", "High"});
        JTextField title = field(), due = field(), total = field(), score = field();
        JTextArea notes = new JTextArea(3, 20);
        notes.setLineWrap(true);
        notes.setWrapStyleWord(true);
        Runnable fill = () -> {
            ct.removeAllItems();
            Subject s = (Subject) cs.getSelectedItem();
            if (s != null) s.comps.forEach(c -> ct.addItem(c.name));
        };
        cs.addActionListener(e -> fill.run());
        String code = old != null ? old.subject : pre != null ? pre.code : null;
        Subject start = null;
        for (Subject s : data.subjects) if (s.code.equals(code)) start = s;
        if (start != null) cs.setSelectedItem(start);
        else if (cs.getItemCount() > 0) cs.setSelectedIndex(0);
        fill.run();
        if (old != null) {
            ct.setSelectedItem(old.type);
            cterm.setSelectedItem(old.term);
            cpri.setSelectedItem(old.priority);
            title.setText(old.title);
            due.setText(old.due.toString());
            total.setText("" + old.total);
            score.setText(old.done() ? num(old.score) : "");
            notes.setText(old.notes);
        } else due.setText(LocalDate.now().toString());

        JPanel p = new JPanel(new GridBagLayout());
        int y = 0;
        y = row(p, y, "Subject", cs);
        y = row(p, y, "Component / type", ct);
        y = row(p, y, "Term", cterm);
        y = row(p, y, inst ? "Grade title" : "Task name", title);
        y = row(p, y, inst ? "Date (yyyy-mm-dd)" : "Due date (yyyy-mm-dd)", due);
        y = row(p, y, "Total items", total);
        y = row(p, y, inst ? "Score" : "Score (optional)", score);
        if (!inst) y = row(p, y, "Priority", cpri);
        row(p, y, inst ? "Remarks" : "Notes", new JScrollPane(notes));

        while (true) {
            int r = JOptionPane.showConfirmDialog(this, p, inst ? "Post Grade" : old == null ? "Add Task" : "Edit Task",
                    JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
            if (r != JOptionPane.OK_OPTION) return null;
            String ttl = clean(title.getText().trim());
            Subject s = (Subject) cs.getSelectedItem();
            if (ttl.isEmpty()) { message("Please enter a " + (inst ? "grade title." : "task name.")); continue; }
            if (ttl.length() > 80) { message("The title is limited to 80 characters."); continue; }
            if (s == null || ct.getSelectedItem() == null) { message("Please choose a subject and a component."); continue; }
            int tot;
            try { tot = Integer.parseInt(total.getText().trim()); } catch (NumberFormatException e) { tot = 0; }
            if (tot < 1 || tot > 100000) { message("Total items must be a whole number from 1 to 100000."); continue; }
            LocalDate dt;
            try { dt = LocalDate.parse(due.getText().trim()); } catch (DateTimeParseException e) {
                message("Date must look like " + LocalDate.now() + ".");
                continue;
            }
            double sc = -1;
            String st = score.getText().trim();
            if (st.isEmpty() && inst) { message("Please enter the score."); continue; }
            if (!st.isEmpty()) {
                try { sc = Double.parseDouble(st); } catch (NumberFormatException e) { sc = -1; }
                if (Double.isNaN(sc) || sc < 0) { message("Score must be a number that is 0 or higher."); continue; }
                if (sc > tot) { message("Score cannot be higher than the total items."); continue; }
            }
            Task t = new Task();
            t.subject = s.code;
            t.title = ttl;
            t.type = (String) ct.getSelectedItem();
            t.term = (String) cterm.getSelectedItem();
            t.priority = inst ? "Medium" : (String) cpri.getSelectedItem();
            t.due = dt;
            t.total = tot;
            t.score = sc;
            t.notes = clean(notes.getText().trim());
            t.postedBy = inst ? user : old != null ? old.postedBy : "";
            return t;
        }
    }

    static int row(JPanel p, int y, String label, JComponent c) {
        GridBagConstraints g = new GridBagConstraints();
        g.gridy = y;
        g.anchor = GridBagConstraints.WEST;
        g.insets = new Insets(5, 4, 5, 14);
        p.add(new JLabel(label), g);
        g.gridx = 1;
        g.weightx = 1;
        g.fill = GridBagConstraints.HORIZONTAL;
        g.insets = new Insets(5, 0, 5, 4);
        c.setPreferredSize(new Dimension(sc(320), sc(c instanceof JScrollPane ? 76 : 34)));
        p.add(c, g);
        return y + 1;
    }

    // ---------- Calendar ----------
    JComponent buildCalendar() {
        JPanel page = new JPanel(new BorderLayout(0, 14));
        page.setOpaque(false);
        page.setBorder(new EmptyBorder(22, 26, 22, 26));
        page.add(heading("Calendar", "Click a date to see the tasks due that day."), BorderLayout.NORTH);
        Btn prev = new Btn("‹", FIELD, TEXT), next = new Btn("›", FIELD, TEXT);
        JPanel head = new JPanel(new BorderLayout());
        head.setOpaque(false);
        monthLabel.setHorizontalAlignment(SwingConstants.CENTER);
        head.add(prev, BorderLayout.WEST);
        head.add(monthLabel, BorderLayout.CENTER);
        head.add(next, BorderLayout.EAST);
        Card left = new Card(CARD, 16);
        left.setLayout(new BorderLayout(0, 8));
        left.setBorder(new EmptyBorder(14, 14, 14, 14));
        size(left, 430, 0);
        left.add(head, BorderLayout.NORTH);
        left.add(calendar);
        Card right = new Card(CARD, 16);
        right.setLayout(new BorderLayout(0, 10));
        right.setBorder(new EmptyBorder(14, 14, 14, 14));
        right.add(dayTitle, BorderLayout.NORTH);
        right.add(plainScroll(table(dayModel)));
        JPanel body = new JPanel(new BorderLayout(14, 0));
        body.setOpaque(false);
        body.add(left, BorderLayout.WEST);
        body.add(right, BorderLayout.CENTER);
        page.add(body);
        prev.addActionListener(e -> calendar.move(-1));
        next.addActionListener(e -> calendar.move(1));
        return page;
    }

    void rebuildDay() {
        dayTitle.setText("Tasks on " + calendar.selected.format(MD));
        monthLabel.setText(calendar.month.format(DateTimeFormatter.ofPattern("MMMM yyyy")));
        dayModel.setRowCount(0);
        for (Task t : d.tasks)
            if (t.due.equals(calendar.selected))
                dayModel.addRow(new Object[]{t.title, t.subject, t.type, t.done() ? num(t.score) + "/" + t.total : "-", t.status()});
        calendar.repaint();
    }

    // ---------- Grades ----------
    void rebuildGrades() {
        gradeBody.removeAll();
        double g = d.gwa();
        put(gradeBody, heading("Grade Report", "Midterm and Final grades per subject, computed from your grading weights."), 12);

        JRadioButton r1 = new JRadioButton("Midterm 50% + Final 50%", !d.thirds), r2 = new JRadioButton("Midterm 1/3 + Final 2/3", d.thirds);
        r1.setFont(font(Font.PLAIN, 13));
        r2.setFont(font(Font.PLAIN, 13));
        ButtonGroup bg = new ButtonGroup();
        bg.add(r1);
        bg.add(r2);
        r1.setOpaque(false);
        r2.setOpaque(false);
        r1.addActionListener(e -> { d.thirds = false; refreshStudent(); });
        r2.addActionListener(e -> { d.thirds = true; refreshStudent(); });
        JPanel mode = new JPanel(new WrapFlow(FlowLayout.LEFT, 12, 0));
        mode.setOpaque(false);
        mode.add(lbl("Final grade formula:", 14, Font.BOLD, TEXT));
        mode.add(r1);
        mode.add(r2);
        put(gradeBody, mode, 12);

        int pass = 0, fail = 0;
        for (Subject s : d.subjects) { double v = d.grade(s); if (!Double.isNaN(v)) { if (v >= PASS) pass++; else fail++; } }
        JPanel tiles = new JPanel(new GridLayout(1, 5, 14, 0));
        tiles.setOpaque(false);
        tiles.add(tile(Double.isNaN(g) ? "-" : String.format("%.1f%%", g), BLUE, "Overall GWA"));
        tiles.add(tile(Double.isNaN(g) ? "-" : numGrade(g), BLUE, "Numerical grade"));
        tiles.add(tile("" + pass, GREEN, "Passing subjects"));
        tiles.add(tile("" + fail, RED, "Failing subjects"));
        tiles.add(tile(d.honor(), honorColor(d.honor()), "Honor status"));
        put(gradeBody, tiles, 14);

        DefaultTableModel sm = model("Code", "Subject", "Midterm", "Final", "Subject grade", "Numerical", "Status");
        for (Subject s : d.subjects) {
            double v = d.grade(s);
            sm.addRow(new Object[]{s.code, s.name, pc(d.termGrade(s, "Midterm")), pc(d.termGrade(s, "Final")),
                    pc(v), Double.isNaN(v) ? "-" : numGrade(v), status(v)});
        }
        JTable st = table(sm);
        DefaultTableModel dm = model("Component", "Group", "Weight %", "Midterm avg", "Final avg");
        Runnable fillDetail = () -> {
            dm.setRowCount(0);
            int r = st.getSelectedRow();
            if (r < 0) return;
            Subject s = d.subjects.get(r);
            for (Comp c : s.comps)
                dm.addRow(new Object[]{c.name, c.group.equals("L") ? "Lecture" : "Lab", c.w, pc(d.compAvg(s, c, "Midterm")), pc(d.compAvg(s, c, "Final"))});
        };
        st.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) { gradeSel = st.getSelectedRow(); fillDetail.run(); }
        });
        Card c1 = titledCard("Subject grades", plainScroll(st));
        size(c1, 100, 230);
        put(gradeBody, c1, 14);

        JPanel row = new JPanel(new GridLayout(1, 2, 14, 0));
        row.setOpaque(false);
        size(row, 100, 250);
        row.add(titledCard("Grading breakdown (select a subject above)", tableScroll(dm)));
        row.add(titledCard("Average by subject", chartOf(d)));
        put(gradeBody, row, 0);
        if (!d.subjects.isEmpty()) {
            int i = Math.min(Math.max(gradeSel, 0), d.subjects.size() - 1);
            st.setRowSelectionInterval(i, i);
        }
        end(gradeBody);
    }

    // ---------- Profile ----------
    JComponent buildProfile() {
        Page f = new Page();
        put(f, heading("Profile", "Your details and display settings."), 14);
        Card card = new Card(CARD, 16);
        card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));
        card.setBorder(new EmptyBorder(16, 16, 16, 16));
        for (JComponent c : new JComponent[]{labeled("Student ID", pId), labeled("Full name", pName), labeled("Course", pCourse),
                labeled("Year level", pYear), labeled("Semester", pSem)}) put(card, c, 10);
        Btn save = new Btn("Save Profile", BLUE, Color.WHITE);
        put(card, save, 0);
        Card set = new Card(CARD, 16);
        set.setLayout(new BoxLayout(set, BoxLayout.Y_AXIS));
        set.setBorder(new EmptyBorder(16, 16, 16, 16));
        numBox.setOpaque(false);
        numBox.setFont(font(Font.PLAIN, 13));
        pHalf.setOpaque(false);
        pThird.setOpaque(false);
        pHalf.setFont(font(Font.PLAIN, 13));
        pThird.setFont(font(Font.PLAIN, 13));
        ButtonGroup bg = new ButtonGroup();
        bg.add(pHalf);
        bg.add(pThird);
        put(set, lbl("Settings", 15, Font.BOLD, TEXT), 8);
        put(set, numBox, 6);
        put(set, lbl("Final grade formula", 13, Font.BOLD, TEXT), 2);
        put(set, pHalf, 0);
        put(set, pThird, 8);
        put(set, lbl("Passing mark: " + PASS + "%   |   Default weights: Lecture 67% / Lab 33%", 12, Font.PLAIN, MUTED), 0);
        put(f, card, 14);
        put(f, set, 0);
        save.addActionListener(e -> saveProfile());
        numBox.addActionListener(e -> { d.numeric = numBox.isSelected(); refreshStudent(); });
        pHalf.addActionListener(e -> { d.thirds = false; refreshStudent(); });
        pThird.addActionListener(e -> { d.thirds = true; refreshStudent(); });
        return scroll(f);
    }

    void fillProfileFields() {
        pId.setText(d.profile[0]);
        pName.setText(d.profile[1]);
        pCourse.setText(d.profile[2]);
        pYear.setSelectedItem(d.profile[3]);
        pSem.setSelectedItem(d.profile[4]);
        numBox.setSelected(d.numeric);
        pHalf.setSelected(!d.thirds);
        pThird.setSelected(d.thirds);
    }

    void saveProfile() {
        String id = pId.getText().trim(), nm = clean(pName.getText().trim()), co = clean(pCourse.getText().trim());
        if (id.isEmpty() || nm.isEmpty() || co.isEmpty()) { message("Please fill in the Student ID, full name and course."); return; }
        if (!id.matches("[A-Za-z0-9-]{3,20}")) { message("Student ID can only have letters, numbers and dashes (3 to 20 characters)."); return; }
        d.profile = new String[]{id, nm, co, (String) pYear.getSelectedItem(), (String) pSem.getSelectedItem()};
        refreshStudent();
        message("Profile saved.");
    }

    // =====================================================================
    //  INSTRUCTOR SIDE
    // =====================================================================
    void buildInstructor() {
        nav("Dashboard", "idash");
        nav("Student Records", "records");
        pagePanel.add(scroll(instBody), "idash");
        pagePanel.add(buildRecords(), "records");
    }

    void refreshInstructor() {
        roster.clear();
        try {
            for (String u : listStudents()) {
                Data sd = loadData(u);
                double g = sd.gwa();
                roster.add(new Object[]{u, sd.profile[0].isEmpty() ? "-" : sd.profile[0], sd.profile[1].isEmpty() ? u : sd.profile[1],
                        sd.profile[2].isEmpty() ? "-" : sd.profile[2], Double.isNaN(g) ? "-" : String.format("%.1f%%", g), sd.honor(), sd});
            }
        } catch (SQLException e) {
            dbError(e);
        }
        rebuildInstDash();
        rebuildRosterTable();
    }

    void rebuildInstDash() {
        instBody.removeAll();
        put(instBody, heading("Instructor Dashboard", "Overview of all registered students."), 16);
        int posted = 0, risk = 0, deans = 0;
        for (Object[] r : roster) {
            Data sd = (Data) r[6];
            for (Task t : sd.tasks) if (t.postedBy.equals(user)) posted++;
            if (r[5].equals("Failed")) risk++;
            if (r[5].equals("Dean's Lister")) deans++;
        }
        JPanel tiles = new JPanel(new GridLayout(1, 4, 14, 0));
        tiles.setOpaque(false);
        tiles.add(tile("" + roster.size(), BLUE, "Registered students"));
        tiles.add(tile("" + posted, BLUE, "Grades posted by me"));
        tiles.add(tile("" + risk, risk > 0 ? RED : GREEN, "Students failing"));
        tiles.add(tile("" + deans, GREEN, "Dean's listers"));
        put(instBody, tiles, 16);
        DefaultTableModel m = model("Username", "Student ID", "Name", "Course", "GWA", "Honor status");
        for (Object[] r : roster) m.addRow(new Object[]{r[0], r[1], r[2], r[3], r[4], r[5]});
        Card c = titledCard("All students", tableScroll(m));
        size(c, 100, 420);
        put(instBody, c, 0);
        end(instBody);
    }

    JComponent buildRecords() {
        JPanel page = new JPanel(new BorderLayout(0, 12));
        page.setOpaque(false);
        page.setBorder(new EmptyBorder(22, 26, 22, 26));
        page.add(heading("Student Records", "Pick a student, then post, edit or delete official grades. Students see them instantly."), BorderLayout.NORTH);

        // left: student list
        rosterTable = table(rosterModel);
        Card left = new Card(CARD, 16);
        left.setLayout(new BorderLayout(0, 10));
        left.setBorder(new EmptyBorder(14, 14, 14, 14));
        size(left, 340, 0);
        Btn reload = new Btn("Reload", Color.WHITE, BLUE);
        JPanel lt = new JPanel(new BorderLayout(8, 0));
        lt.setOpaque(false);
        lt.add(rosterSearch, BorderLayout.CENTER);
        lt.add(reload, BorderLayout.EAST);
        left.add(lt, BorderLayout.NORTH);
        left.add(plainScroll(rosterTable));

        // right: records
        recTable = table(recModel);
        Card right = new Card(CARD, 16);
        right.setLayout(new BorderLayout(0, 10));
        right.setBorder(new EmptyBorder(14, 14, 14, 14));
        Btn post = new Btn("+ Post Grade", BLUE, Color.WHITE), edit = new Btn("Edit", Color.WHITE, BLUE), del = new Btn("Delete", Color.WHITE, RED);
        JPanel top = new JPanel(new BorderLayout(0, 6));
        top.setOpaque(false);
        top.add(recHeader, BorderLayout.NORTH);
        top.add(toolbar(lbl("Subject", 13, Font.BOLD, TEXT), cbRecSubject, post, edit, del), BorderLayout.CENTER);
        top.add(recSummary, BorderLayout.SOUTH);
        right.add(top, BorderLayout.NORTH);
        right.add(plainScroll(recTable));

        JPanel body = new JPanel(new BorderLayout(14, 0));
        body.setOpaque(false);
        body.add(left, BorderLayout.WEST);
        body.add(right, BorderLayout.CENTER);
        page.add(body);

        size(rosterSearch, 170, 36);
        onChange(rosterSearch, this::rebuildRosterTable);
        rosterTable.getSelectionModel().addListSelectionListener(e -> {
            if (e.getValueIsAdjusting() || adjusting) return;
            int r = rosterTable.getSelectedRow();
            if (r < 0 || r >= shownRoster.size()) return;
            selUser = (String) shownRoster.get(r)[0];
            sel = loadData(selUser);
            adjusting = true;
            cbRecSubject.removeAllItems();
            sel.subjects.forEach(cbRecSubject::addItem);
            adjusting = false;
            rebuildRecords();
        });
        cbRecSubject.addActionListener(e -> { if (!adjusting) rebuildRecords(); });
        post.addActionListener(e -> postGrade());
        edit.addActionListener(e -> editGrade());
        del.addActionListener(e -> deleteGrade());
        reload.addActionListener(e -> reloadInstructor());
        return page;
    }

    void rebuildRosterTable() {
        adjusting = true;
        rosterModel.setRowCount(0);
        shownRoster.clear();
        String q = rosterSearch.getText().trim().toLowerCase();
        int keep = -1;
        for (Object[] r : roster) {
            if (!(r[0] + " " + r[1] + " " + r[2]).toLowerCase().contains(q)) continue;
            if (r[0].equals(selUser)) keep = shownRoster.size();
            shownRoster.add(r);
            rosterModel.addRow(new Object[]{r[1], r[2], r[3], r[4]});
        }
        if (keep >= 0) rosterTable.setRowSelectionInterval(keep, keep);
        adjusting = false;
    }

    void reloadInstructor() {
        refreshInstructor();
        if (selUser != null) {
            sel = loadData(selUser);
            Subject cur = (Subject) cbRecSubject.getSelectedItem();
            adjusting = true;
            cbRecSubject.removeAllItems();
            sel.subjects.forEach(cbRecSubject::addItem);
            if (cur != null) for (Subject s : sel.subjects) if (s.code.equals(cur.code)) cbRecSubject.setSelectedItem(s);
            adjusting = false;
            rebuildRecords();
        }
    }

    void rebuildRecords() {
        recModel.setRowCount(0);
        shownRecs.clear();
        if (sel == null) { recSummary.setText(" "); return; }
        String nm = sel.profile[1].isEmpty() ? selUser : sel.profile[1];
        recHeader.setText(nm + (sel.profile[0].isEmpty() ? "" : "  |  " + sel.profile[0]) + (sel.profile[2].isEmpty() ? "" : "  |  " + sel.profile[2]));
        Subject s = (Subject) cbRecSubject.getSelectedItem();
        if (s == null) {
            recSummary.setText("<html>This student has no subjects yet.<br>The student must add the subject first.</html>");
            return;
        }
        List<Task> list = new ArrayList<>();
        for (Task t : sel.tasks) if (t.subject.equals(s.code)) list.add(t);
        list.sort(Comparator.comparing((Task t) -> t.term).thenComparing(t -> t.due));
        for (Task t : list) {
            shownRecs.add(t);
            recModel.addRow(new Object[]{t.title, t.type, t.term, t.due.format(MD), t.done() ? num(t.score) + "/" + t.total : "-",
                    t.done() ? String.format("%.1f%%", t.score * 100 / t.total) : "-", t.byInstructor() ? t.postedBy : "Student"});
        }
        double m = sel.termGrade(s, "Midterm"), f = sel.termGrade(s, "Final"), g = sel.grade(s);
        recSummary.setText("<html>Midterm " + pc(m) + " &nbsp;|&nbsp; Final " + pc(f) + " &nbsp;|&nbsp; Weights " + (sel.thirds ? "1/3 : 2/3" : "50 : 50")
                + "<br>Subject grade " + show(g, true) + " &nbsp;-&nbsp; " + status(g) + "</html>");
        recSummary.setForeground(Double.isNaN(g) ? AMBER : g >= PASS ? GREEN : RED);
    }

    void postGrade() {
        if (sel == null) { message("Select a student first."); return; }
        if (sel.subjects.isEmpty()) { message("This student has no subjects yet. The student must add the subject first."); return; }
        Task t = taskDialog(sel, null, true, (Subject) cbRecSubject.getSelectedItem());
        if (t == null) return;
        sel.tasks.add(t);
        saveInstructorTasks();
        reloadInstructor();
    }

    Task selectedRec() {
        int r = recTable.getSelectedRow();
        if (sel == null || r < 0) { message("Please select a grade record first."); return null; }
        return shownRecs.get(r);
    }

    void editGrade() {
        Task t = selectedRec();
        if (t == null) return;
        if (!t.postedBy.equals(user)) { message("You can only edit grades you posted yourself. Entries made by the student are view-only."); return; }
        Task n = taskDialog(sel, t, true, null);
        if (n == null) return;
        sel.tasks.set(sel.tasks.indexOf(t), n);
        saveInstructorTasks();
        reloadInstructor();
    }

    void deleteGrade() {
        Task t = selectedRec();
        if (t == null) return;
        if (!t.postedBy.equals(user)) { message("You can only delete grades you posted yourself."); return; }
        if (JOptionPane.showConfirmDialog(this, "Delete the grade \"" + t.title + "\"?", "Delete", JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) return;
        sel.tasks.remove(t);
        saveInstructorTasks();
        reloadInstructor();
    }

    // =====================================================================
    //  MYSQL
    // =====================================================================
    void connect() throws SQLException {
        db = DriverManager.getConnection(DB_URL, DB_USER, DB_PASS);
        try (Statement st = db.createStatement()) {
            st.execute("CREATE TABLE IF NOT EXISTS users (username VARCHAR(30) PRIMARY KEY, password_hash CHAR(64) NOT NULL, "
                    + "role VARCHAR(12) NOT NULL DEFAULT 'student')");
            st.execute("CREATE TABLE IF NOT EXISTS profiles (username VARCHAR(30) PRIMARY KEY, student_id VARCHAR(20), "
                    + "full_name VARCHAR(255), course VARCHAR(255), year_level VARCHAR(20), semester VARCHAR(20), show_numeric BOOLEAN, "
                    + "term_thirds BOOLEAN, FOREIGN KEY (username) REFERENCES users(username) ON DELETE CASCADE)");
            st.execute("CREATE TABLE IF NOT EXISTS subjects (id INT AUTO_INCREMENT PRIMARY KEY, username VARCHAR(30) NOT NULL, "
                    + "code VARCHAR(15) NOT NULL, name VARCHAR(60) NOT NULL, lecture_pct INT NOT NULL, UNIQUE (username, code), "
                    + "FOREIGN KEY (username) REFERENCES users(username) ON DELETE CASCADE)");
            st.execute("CREATE TABLE IF NOT EXISTS components (id INT AUTO_INCREMENT PRIMARY KEY, subject_id INT NOT NULL, "
                    + "name VARCHAR(255) NOT NULL, grp CHAR(1) NOT NULL, weight INT NOT NULL, "
                    + "FOREIGN KEY (subject_id) REFERENCES subjects(id) ON DELETE CASCADE)");
            st.execute("CREATE TABLE IF NOT EXISTS tasks (id INT AUTO_INCREMENT PRIMARY KEY, username VARCHAR(30) NOT NULL, "
                    + "subject_code VARCHAR(15) NOT NULL, title VARCHAR(80) NOT NULL, type VARCHAR(255) NOT NULL, term VARCHAR(10) NOT NULL DEFAULT 'Midterm', "
                    + "priority VARCHAR(10), due_date DATE NOT NULL, total_items INT NOT NULL, score DOUBLE NULL, notes TEXT, "
                    + "posted_by VARCHAR(30) NOT NULL DEFAULT '', FOREIGN KEY (username) REFERENCES users(username) ON DELETE CASCADE)");
        }
    }

    void run(String sql, Object... args) throws SQLException {
        try (PreparedStatement ps = db.prepareStatement(sql)) {
            for (int i = 0; i < args.length; i++) ps.setObject(i + 1, args[i]);
            ps.executeUpdate();
        }
    }

    void sql(String q, Object... a) {
        try { run(q, a); } catch (SQLException e) { dbError(e); }
    }

    void dbError(SQLException e) { message("Database error: " + e.getMessage()); }

    String[] findUser(String u) throws SQLException {
        try (PreparedStatement ps = db.prepareStatement("SELECT password_hash, role FROM users WHERE username = ?")) {
            ps.setString(1, u);
            try (ResultSet r = ps.executeQuery()) { return r.next() ? new String[]{r.getString(1), r.getString(2)} : null; }
        }
    }

    List<String> listStudents() throws SQLException {
        List<String> l = new ArrayList<>();
        try (Statement st = db.createStatement(); ResultSet r = st.executeQuery("SELECT username FROM users WHERE role = 'student' ORDER BY username")) {
            while (r.next()) l.add(r.getString(1));
        }
        return l;
    }

    void insertTask(String u, Task t) throws SQLException {
        run("INSERT INTO tasks (username, subject_code, title, type, term, priority, due_date, total_items, score, notes, posted_by) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                u, t.subject, t.title, t.type, t.term, t.priority, java.sql.Date.valueOf(t.due), t.total, t.done() ? (Object) t.score : null, t.notes, t.postedBy);
    }

    /**
     * Student save: replaces the student's subjects, weights, profile and OWN tasks.
     * Grades posted by instructors are never touched here, so a student can't erase them.
     */
    void saveData(String u, Data x) {
        if (u == null) return;
        try {
            db.setAutoCommit(false);
            try {
                run("DELETE FROM subjects WHERE username = ?", u);                  // components go with them
                run("DELETE FROM tasks WHERE username = ? AND posted_by = ''", u);
                run("REPLACE INTO profiles (username, student_id, full_name, course, year_level, semester, show_numeric, term_thirds) VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                        u, x.profile[0], x.profile[1], x.profile[2], x.profile[3], x.profile[4], x.numeric, x.thirds);
                for (Subject s : x.subjects) {
                    int id;
                    try (PreparedStatement ps = db.prepareStatement("INSERT INTO subjects (username, code, name, lecture_pct) VALUES (?, ?, ?, ?)", Statement.RETURN_GENERATED_KEYS)) {
                        ps.setString(1, u);
                        ps.setString(2, s.code);
                        ps.setString(3, s.name);
                        ps.setInt(4, s.lec);
                        ps.executeUpdate();
                        try (ResultSet k = ps.getGeneratedKeys()) { k.next(); id = k.getInt(1); }
                    }
                    for (Comp c : s.comps) run("INSERT INTO components (subject_id, name, grp, weight) VALUES (?, ?, ?, ?)", id, c.name, c.group, c.w);
                }
                for (Task t : x.tasks) if (!t.byInstructor()) insertTask(u, t);
                db.commit();
            } catch (SQLException e) {
                db.rollback();
                throw e;
            } finally {
                db.setAutoCommit(true);
            }
        } catch (SQLException e) {
            dbError(e);
        }
    }

    /** Instructor save: replaces only the grades THIS instructor posted for the opened student. */
    void saveInstructorTasks() {
        try {
            db.setAutoCommit(false);
            try {
                run("DELETE FROM tasks WHERE username = ? AND posted_by = ?", selUser, user);
                for (Task t : sel.tasks) if (t.postedBy.equals(user)) insertTask(selUser, t);
                db.commit();
            } catch (SQLException e) {
                db.rollback();
                throw e;
            } finally {
                db.setAutoCommit(true);
            }
        } catch (SQLException e) {
            dbError(e);
        }
    }

    Data loadData(String u) {
        Data x = new Data();
        try {
            try (PreparedStatement ps = db.prepareStatement("SELECT student_id, full_name, course, year_level, semester, show_numeric, term_thirds FROM profiles WHERE username = ?")) {
                ps.setString(1, u);
                try (ResultSet r = ps.executeQuery()) {
                    if (r.next()) {
                        x.profile = new String[]{nz(r.getString(1)), nz(r.getString(2)), nz(r.getString(3)),
                                r.getString(4) == null ? "1st Year" : r.getString(4), r.getString(5) == null ? "1st Semester" : r.getString(5)};
                        x.numeric = r.getBoolean(6);
                        x.thirds = r.getBoolean(7);
                    }
                }
            }
            try (PreparedStatement ps = db.prepareStatement("SELECT id, code, name, lecture_pct FROM subjects WHERE username = ? ORDER BY id");
                 PreparedStatement pc = db.prepareStatement("SELECT name, grp, weight FROM components WHERE subject_id = ? ORDER BY id")) {
                ps.setString(1, u);
                try (ResultSet r = ps.executeQuery()) {
                    while (r.next()) {
                        Subject s = new Subject();
                        s.code = r.getString(2);
                        s.name = r.getString(3);
                        s.lec = r.getInt(4);
                        pc.setInt(1, r.getInt(1));
                        try (ResultSet c = pc.executeQuery()) {
                            while (c.next()) s.comps.add(new Comp(c.getString(1), c.getString(2), c.getInt(3)));
                        }
                        x.subjects.add(s);
                    }
                }
            }
            try (PreparedStatement ps = db.prepareStatement("SELECT subject_code, title, type, term, priority, due_date, total_items, score, notes, posted_by FROM tasks WHERE username = ? ORDER BY id")) {
                ps.setString(1, u);
                try (ResultSet r = ps.executeQuery()) {
                    while (r.next()) {
                        Task t = new Task();
                        t.subject = r.getString(1);
                        t.title = r.getString(2);
                        t.type = r.getString(3);
                        t.term = r.getString(4);
                        t.priority = nz(r.getString(5));
                        t.due = r.getDate(6).toLocalDate();
                        t.total = r.getInt(7);
                        double sc = r.getDouble(8);
                        t.score = r.wasNull() ? -1 : sc;
                        t.notes = nz(r.getString(9));
                        t.postedBy = nz(r.getString(10));
                        x.tasks.add(t);
                    }
                }
            }
        } catch (SQLException e) {
            dbError(e);
        }
        return x;
    }

    static String hash(String password) {
        try {
            StringBuilder sb = new StringBuilder();
            for (byte b : MessageDigest.getInstance("SHA-256").digest(password.getBytes(StandardCharsets.UTF_8)))
                sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (Exception e) {
            return password;
        }
    }

    // =====================================================================
    //  HELPERS
    // =====================================================================
    void message(String text) { JOptionPane.showMessageDialog(this, text, "Student Academic Tracker", JOptionPane.INFORMATION_MESSAGE); }

    static String nz(String s) { return s == null ? "" : s; }

    static String clean(String s) { return s.replaceAll("[\\t\\r\\n]", " "); }

    static String num(double v) { return v == Math.rint(v) ? "" + (long) v : "" + v; }

    static String pc(double v) { return Double.isNaN(v) ? "-" : String.format("%.1f%%", v); }

    static String status(double g) { return Double.isNaN(g) ? "INCOMPLETE" : g >= PASS ? "PASSING" : "FAILING"; }

    static String show(double g, boolean numeric) { return Double.isNaN(g) ? "-" : String.format("%.1f%%", g) + (numeric ? " (" + numGrade(g) + ")" : ""); }

    /** 75% is the lowest passing mark (3.00). Anything below 75% is 5.00. */
    static String numGrade(double g) {
        double[] cut = {96, 93, 90, 87, 84, 81, 78, 76, 75};
        String[] v = {"1.00", "1.25", "1.50", "1.75", "2.00", "2.25", "2.50", "2.75", "3.00"};
        for (int i = 0; i < cut.length; i++) if (g >= cut[i]) return v[i];
        return "5.00";
    }

    static Color honorColor(String h) { return h.equals("Failed") ? RED : h.equals("Passed") ? BLUE : h.equals("Dean's Lister") ? GREEN : MUTED; }

    static List<Task> sorted(List<Task> in) {
        List<Task> list = new ArrayList<>(in);
        list.sort(Comparator.comparing((Task t) -> t.due).thenComparing(Task::done));
        return list;
    }

    static JComponent chartOf(Data x) {
        List<Double> v = new ArrayList<>();
        List<String> n = new ArrayList<>();
        for (Subject s : x.subjects) { double g = x.grade(s); if (!Double.isNaN(g)) { v.add(g); n.add(s.code); } }
        double[] vals = new double[v.size()];
        for (int i = 0; i < vals.length; i++) vals[i] = v.get(i);
        return new Chart(vals, n.toArray(new String[0]));
    }

    static JPanel col() {
        JPanel p = new JPanel();
        p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS));
        p.setOpaque(false);
        return p;
    }

    static JLabel lbl(String text, int size, int style, Color color) {
        JLabel l = new JLabel(text);
        l.setFont(font(style, size));
        l.setForeground(color);
        return l;
    }

    static void put(JPanel body, JComponent c, int gap) {
        c.setAlignmentX(0f);
        int h = c.getPreferredSize().height;
        c.setMaximumSize(new Dimension(Integer.MAX_VALUE, h));
        c.putClientProperty("bm", h / scale);
        body.add(c);
        if (gap > 0) body.add(Box.createVerticalStrut(gap));
    }

    static void end(JPanel p) { p.revalidate(); p.repaint(); }

    static JPanel heading(String title, String sub) {
        JPanel p = col();
        p.add(lbl(title, 28, Font.BOLD, TEXT));
        p.add(Box.createVerticalStrut(2));
        p.add(lbl(sub, 14, Font.PLAIN, MUTED));
        for (Component c : p.getComponents()) ((JComponent) c).setAlignmentX(0f);
        return p;
    }

    static JPanel labeled(String text, JComponent c) {
        JPanel p = col();
        put(p, lbl(text, 13, Font.BOLD, TEXT), 3);
        put(p, c, 0);
        return p;
    }

    static JPanel toolbar(JComponent... items) {
        JPanel p = new JPanel(new WrapFlow(FlowLayout.LEFT, 8, 4));
        p.setOpaque(false);
        for (JComponent c : items) p.add(c);
        return p;
    }

    static JComponent tile(String value, Color vc, String name) {
        Card c = new Card(CARD, 16);
        c.setLayout(new BoxLayout(c, BoxLayout.Y_AXIS));
        c.setBorder(new EmptyBorder(16, 18, 16, 18));
        JLabel v = lbl(value, 24, Font.BOLD, vc), n = lbl(name, 13, Font.PLAIN, MUTED);
        v.setAlignmentX(0f);
        n.setAlignmentX(0f);
        c.add(v);
        c.add(Box.createVerticalStrut(4));
        c.add(n);
        return c;
    }

    static Card titledCard(String title, JComponent content) {
        Card c = new Card(CARD, 16);
        c.setLayout(new BorderLayout(0, 8));
        c.setBorder(new EmptyBorder(14, 14, 14, 14));
        c.add(lbl(title, 15, Font.BOLD, TEXT), BorderLayout.NORTH);
        c.add(content);
        return c;
    }

    static DefaultTableModel model(String... cols) {
        return new DefaultTableModel(cols, 0) {
            public boolean isCellEditable(int r, int c) { return false; }
        };
    }

    static JScrollPane plainScroll(JTable t) {
        JScrollPane sp = new JScrollPane(t);
        sp.setBorder(new LineBorder(LINE, 1));
        sp.getViewport().setBackground(Color.WHITE);
        sp.addComponentListener(new ComponentAdapter() {
            public void componentResized(ComponentEvent e) { scheduleFit(t); }
        });
        scheduleFit(t);
        return sp;
    }

    /** Runs fit() shortly after the last change, so many quick changes only trigger one pass. */
    static void scheduleFit(JTable t) {
        Timer tm = (Timer) t.getClientProperty("fitTimer");
        if (tm == null) {
            tm = new Timer(40, e -> fit(t));
            tm.setRepeats(false);
            t.putClientProperty("fitTimer", tm);
        }
        tm.restart();
    }

    /** Sizes every column to its content so no word is cut short. Scrolls sideways only when the table is too wide. */
    static void fit(JTable t) {
        if (!(t.getParent() instanceof JViewport)) return;
        int vw = t.getParent().getWidth();
        if (vw <= 0 || t.getColumnCount() == 0) return;
        int[] w = new int[t.getColumnCount()];
        int total = 0;
        for (int c = 0; c < w.length; c++) {
            TableColumn col = t.getColumnModel().getColumn(c);
            Component hc = t.getTableHeader().getDefaultRenderer().getTableCellRendererComponent(t, col.getHeaderValue(), false, false, -1, c);
            int mw = hc.getPreferredSize().width;
            for (int r = 0; r < t.getRowCount(); r++)
                mw = Math.max(mw, t.prepareRenderer(t.getCellRenderer(r, c), r, c).getPreferredSize().width);
            w[c] = Math.min(mw + sc(10), sc(340));
            total += w[c];
        }
        t.setAutoResizeMode(total <= vw ? JTable.AUTO_RESIZE_ALL_COLUMNS : JTable.AUTO_RESIZE_OFF);
        for (int c = 0; c < w.length; c++) {
            TableColumn col = t.getColumnModel().getColumn(c);
            col.setPreferredWidth(w[c]);
            if (total > vw) col.setWidth(w[c]);
        }
        t.revalidate();
        t.repaint();
    }

    static JScrollPane tableScroll(DefaultTableModel m) { return plainScroll(table(m)); }

    static JTable table(DefaultTableModel m) {
        JTable t = new JTable(m);
        m.addTableModelListener(e -> scheduleFit(t));
        t.setRowHeight(sc(30));
        t.putClientProperty("br", 30f);
        t.setFont(font(Font.PLAIN, 13));
        t.setShowVerticalLines(false);
        t.setGridColor(LINE);
        t.setFillsViewportHeight(true);
        t.setSelectionBackground(new Color(214, 229, 252));
        t.setSelectionForeground(TEXT);
        JTableHeader h = t.getTableHeader();
        h.setReorderingAllowed(false);
        h.setDefaultRenderer(new DefaultTableCellRenderer() {
            public Component getTableCellRendererComponent(JTable tb, Object v, boolean s, boolean f, int r, int c) {
                JLabel l = (JLabel) super.getTableCellRendererComponent(tb, v, false, false, r, c);
                l.setOpaque(true);
                l.setBackground(NAVY);
                l.setForeground(Color.WHITE);
                l.setFont(font(Font.BOLD, 12));
                l.setBorder(new EmptyBorder(0, 8, 0, 8));
                return l;
            }
        });
        size(h, 100, 34);
        t.setDefaultRenderer(Object.class, new DefaultTableCellRenderer() {
            public Component getTableCellRendererComponent(JTable tb, Object v, boolean sel, boolean foc, int r, int c) {
                JLabel l = (JLabel) super.getTableCellRendererComponent(tb, v, sel, false, r, c);
                String s = String.valueOf(v);
                Color col = TEXT;
                switch (s) {
                    case "Overdue": case "FAILING": case "Failed": col = RED; break;
                    case "Completed": case "PASSING": case "Passed": case "Dean's Lister": col = GREEN; break;
                    case "Pending": col = BLUE; break;
                    case "INCOMPLETE": col = AMBER; break;
                    default:
                }
                l.setForeground(col);
                if (!sel) l.setBackground(r % 2 == 0 ? Color.WHITE : FIELD);
                l.setBorder(new EmptyBorder(0, 8, 0, 8));
                l.setToolTipText(s);
                return l;
            }
        });
        return t;
    }

    static JScrollPane scroll(Page body) {
        body.setBorder(new EmptyBorder(22, 26, 22, 26));
        JScrollPane sp = new JScrollPane(body);
        sp.setOpaque(false);
        sp.getViewport().setOpaque(false);
        sp.setBorder(null);
        sp.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        sp.getVerticalScrollBar().setUnitIncrement(20);
        return sp;
    }

    static JTextField field() {
        JTextField f = new JTextField();
        style(f);
        return f;
    }

    static <T> JComboBox<T> combo(JComboBox<T> c) {
        c.setBackground(FIELD);
        c.setForeground(TEXT);
        c.setFont(font(Font.PLAIN, 13));
        size(c, 170, 36);
        return c;
    }

    static void style(JTextField f) {
        f.setBackground(FIELD);
        f.setForeground(TEXT);
        f.setCaretColor(BLUE);
        f.setFont(font(Font.PLAIN, 14));
        size(f, 260, 38);
        f.setBorder(BorderFactory.createCompoundBorder(new LineBorder(LINE, 1, true), new EmptyBorder(2, 10, 2, 10)));
    }

    static void onChange(JTextComponent c, Runnable r) {
        c.getDocument().addDocumentListener(new DocumentListener() {
            public void insertUpdate(DocumentEvent e) { r.run(); }
            public void removeUpdate(DocumentEvent e) { r.run(); }
            public void changedUpdate(DocumentEvent e) { r.run(); }
        });
    }

    // =====================================================================
    //  CUSTOM COMPONENTS
    // =====================================================================
    /** Flow layout that wraps to a new line when the panel is too narrow (so no button is ever cut off). */
    static class WrapFlow extends FlowLayout {
        WrapFlow(int align, int hgap, int vgap) { super(align, hgap, vgap); }

        public Dimension preferredLayoutSize(Container t) { return measure(t, true); }

        public Dimension minimumLayoutSize(Container t) {
            Dimension m = measure(t, false);
            m.width -= getHgap() + 1;
            return m;
        }

        Dimension measure(Container target, boolean pref) {
            synchronized (target.getTreeLock()) {
                Container top = target;
                while (top.getSize().width == 0 && top.getParent() != null) top = top.getParent();
                int tw = top.getSize().width == 0 ? Integer.MAX_VALUE : top.getSize().width;
                Insets in = target.getInsets();
                int maxW = tw - (in.left + in.right + getHgap() * 2);
                Dimension dim = new Dimension(0, 0);
                int rowW = 0, rowH = 0;
                for (Component m : target.getComponents()) {
                    if (!m.isVisible()) continue;
                    Dimension s = pref ? m.getPreferredSize() : m.getMinimumSize();
                    if (rowW > 0 && rowW + getHgap() + s.width > maxW) {
                        addRow(dim, rowW, rowH);
                        rowW = 0;
                        rowH = 0;
                    }
                    if (rowW > 0) rowW += getHgap();
                    rowW += s.width;
                    rowH = Math.max(rowH, s.height);
                }
                addRow(dim, rowW, rowH);
                dim.width += in.left + in.right + getHgap() * 2;
                dim.height += in.top + in.bottom + getVgap() * 2;
                return dim;
            }
        }

        void addRow(Dimension dim, int rowW, int rowH) {
            dim.width = Math.max(dim.width, rowW);
            if (dim.height > 0) dim.height += getVgap();
            dim.height += rowH;
        }
    }

    /** Scrollable column that follows the width of the window. */
    static class Page extends JPanel implements Scrollable {
        Page() { setLayout(new BoxLayout(this, BoxLayout.Y_AXIS)); setOpaque(false); }

        public Dimension getPreferredScrollableViewportSize() { return getPreferredSize(); }

        public int getScrollableUnitIncrement(Rectangle r, int o, int dir) { return 20; }

        public int getScrollableBlockIncrement(Rectangle r, int o, int dir) { return 100; }

        public boolean getScrollableTracksViewportWidth() { return true; }

        public boolean getScrollableTracksViewportHeight() { return false; }
    }

    static class Btn extends JButton {
        final Color bg;

        Btn(String text, Color bg, Color fg) {
            super(text);
            this.bg = bg;
            setForeground(fg);
            setFont(font(Font.BOLD, 12));
            setContentAreaFilled(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setOpaque(false);
            setRolloverEnabled(true);
            setBorder(new EmptyBorder(9, 16, 9, 16));
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        }

        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(getModel().isRollover() ? bg.darker() : bg);
            g2.fillRoundRect(0, 0, getWidth(), getHeight(), 14, 14);
            if (bg.equals(Color.WHITE)) {
                g2.setColor(LINE);
                g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 14, 14);
            }
            g2.dispose();
            super.paintComponent(g);
        }
    }

    static class NavBtn extends JButton {
        boolean on;

        NavBtn(String text) {
            super(text);
            setHorizontalAlignment(SwingConstants.LEFT);
            setFont(font(Font.BOLD, 15));
            setForeground(SOFT);
            setContentAreaFilled(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setOpaque(false);
            setRolloverEnabled(true);
            setBorder(new EmptyBorder(11, 18, 11, 18));
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            maxH(this, 48);
            setAlignmentX(0f);
        }

        void set(boolean v) { on = v; setForeground(v ? Color.WHITE : SOFT); repaint(); }

        protected void paintComponent(Graphics g) {
            if (on || getModel().isRollover()) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(on ? new Color(59, 100, 190) : new Color(40, 56, 112));
                g2.fillRoundRect(0, 0, getWidth(), getHeight(), 12, 12);
                g2.dispose();
            }
            super.paintComponent(g);
        }
    }

    static class Card extends JPanel {
        final Color color;
        final int arc;

        Card(Color color, int arc) { this.color = color; this.arc = arc; setOpaque(false); }

        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(color);
            g2.fillRoundRect(0, 0, getWidth(), getHeight(), arc, arc);
            g2.setColor(LINE);
            g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, arc, arc);
            g2.dispose();
        }
    }

    /** Round white badge with the app logo inside. Its size follows the scale. */
    static class LogoBadge extends JComponent {
        final int base;

        LogoBadge(int base) { this.base = base; setOpaque(false); }

        public Dimension getPreferredSize() { int s = sc(base); return new Dimension(s, s); }

        public Dimension getMaximumSize() { return getPreferredSize(); }

        public Dimension getMinimumSize() { return getPreferredSize(); }

        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            g2.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            int s = Math.min(getWidth(), getHeight());
            g2.setColor(Color.WHITE);
            g2.fillOval(0, 0, s - 1, s - 1);
            if (logo != null) {
                int box = (int) (s * 0.68);
                double ar = (double) logo.getWidth() / logo.getHeight();
                int w = box, h = (int) (box / ar);
                if (h > box) { h = box; w = (int) (box * ar); }
                g2.drawImage(logo, (s - w) / 2, (s - h) / 2, w, h, null);
            } else {
                g2.setColor(BLUE);
                g2.setFont(new Font("SansSerif", Font.BOLD, s / 3));
                FontMetrics fm = g2.getFontMetrics();
                g2.drawString("SAT", (s - fm.stringWidth("SAT")) / 2, (s + fm.getAscent() - fm.getDescent()) / 2);
            }
            g2.dispose();
        }
    }

    /** Bar chart of subject grades (0-100): green = passing, red = failing. */
    static class Chart extends JComponent {
        final double[] v;
        final String[] n;

        Chart(double[] v, String[] n) { this.v = v; this.n = n; }

        public Dimension getPreferredSize() { return new Dimension(sc(300), sc(160)); }

        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            int l = sc(38), r = getWidth() - sc(8), t = sc(10), b = getHeight() - sc(24);
            g2.setFont(font(Font.PLAIN, 11));
            for (int i = 0; i <= 4; i++) {
                int y = b - (b - t) * i / 4;
                g2.setColor(LINE);
                g2.drawLine(l, y, r, y);
                g2.setColor(MUTED);
                g2.drawString("" + i * 25, sc(6), y + sc(4));
            }
            if (v.length == 0) {
                String s = "No graded subjects yet";
                g2.setColor(MUTED);
                g2.drawString(s, (l + r - g2.getFontMetrics().stringWidth(s)) / 2, (t + b) / 2);
            }
            int slot = v.length == 0 ? 1 : (r - l) / v.length, bw = Math.min(sc(64), slot * 2 / 3);
            for (int i = 0; i < v.length; i++) {
                int h = (int) ((b - t) * Math.min(v[i], 100) / 100), x = l + slot * i + (slot - bw) / 2;
                g2.setColor(v[i] >= PASS ? GREEN : RED);
                g2.fillRoundRect(x, b - h, bw, h, 8, 8);
                g2.setColor(MUTED);
                g2.drawString(n[i], x + (bw - g2.getFontMetrics().stringWidth(n[i])) / 2, b + sc(16));
            }
            g2.dispose();
        }
    }

    /** Month grid with a dot under days that have tasks (green = all done, red = something left). */
    class CalendarGrid extends JComponent {
        YearMonth month = YearMonth.now();
        LocalDate selected = LocalDate.now();

        CalendarGrid() {
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            addMouseListener(new MouseAdapter() {
                public void mouseClicked(MouseEvent e) {
                    int cw = getWidth() / 7, hh = sc(30), ch = (getHeight() - hh) / 6;
                    if (e.getY() < hh || cw <= 0 || ch <= 0) return;
                    int day = ((e.getY() - hh) / ch) * 7 + (e.getX() / cw) - offset() + 1;
                    if (day >= 1 && day <= month.lengthOfMonth()) { selected = month.atDay(day); rebuildDay(); }
                }
            });
        }

        public Dimension getPreferredSize() { return new Dimension(sc(380), sc(300)); }

        void move(int n) {
            month = month.plusMonths(n);
            selected = month.equals(YearMonth.now()) ? LocalDate.now() : month.atDay(1);
            rebuildDay();
        }

        int offset() { return month.atDay(1).getDayOfWeek().getValue() % 7; }

        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            int cw = getWidth() / 7, hh = sc(30), ch = (getHeight() - hh) / 6;
            int dia = (int) (Math.min(cw, ch) * 0.74);
            float dayFont = Math.max(11f, dia * 0.42f);
            String[] days = {"Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat"};
            g2.setFont(font(Font.BOLD, 12));
            g2.setColor(MUTED);
            for (int i = 0; i < 7; i++) center(g2, days[i], i * cw + cw / 2, hh / 2 + sc(5));
            for (int day = 1; day <= month.lengthOfMonth(); day++) {
                int idx = offset() + day - 1, cx = (idx % 7) * cw + cw / 2, cy = hh + (idx / 7) * ch + ch / 2;
                LocalDate date = month.atDay(day);
                boolean on = date.equals(selected);
                if (on) {
                    g2.setColor(BLUE);
                    g2.fillOval(cx - dia / 2, cy - dia / 2 - dia / 12, dia, dia);
                } else if (date.equals(LocalDate.now())) {
                    g2.setColor(BLUE);
                    g2.setStroke(new BasicStroke(1.5f));
                    g2.drawOval(cx - dia / 2, cy - dia / 2 - dia / 12, dia, dia);
                }
                g2.setFont(new Font("SansSerif", on ? Font.BOLD : Font.PLAIN, 14).deriveFont(dayFont));
                g2.setColor(on ? Color.WHITE : TEXT);
                center(g2, "" + day, cx, cy - dia / 12 + g2.getFontMetrics().getAscent() / 2 - g2.getFontMetrics().getDescent() / 2);
                int count = 0, dn = 0;
                if (d != null) for (Task t : d.tasks) if (t.due.equals(date)) { count++; if (t.done()) dn++; }
                if (count > 0) {
                    int dot = Math.max(5, dia / 7);
                    g2.setColor(dn == count ? GREEN : RED);
                    g2.fillOval(cx - dot / 2, cy + dia / 2 - dia / 12 + 1, dot, dot);
                }
            }
            g2.dispose();
        }

        void center(Graphics2D g2, String s, int x, int y) { g2.drawString(s, x - g2.getFontMetrics().stringWidth(s) / 2, y); }
    }

    // =====================================================================
    //  MAIN
    // =====================================================================
    public static void main(String[] args) {
        try { UIManager.setLookAndFeel(UIManager.getCrossPlatformLookAndFeelClassName()); } catch (Exception e) { }
        UIManager.put("OptionPane.background", Color.WHITE);
        UIManager.put("Panel.background", Color.WHITE);
        UIManager.put("OptionPane.messageForeground", TEXT);
        SwingUtilities.invokeLater(() -> {
            Dimension scr = Toolkit.getDefaultToolkit().getScreenSize();
            int w = Math.min(1366, (int) (scr.width * 0.95)), h = Math.min(820, (int) (scr.height * 0.92));
            scale = computeScale(w, h);
            applyUIDefaults();
            SAT app = new SAT(w, h);
            try {
                app.connect();
            } catch (SQLException e) {
                JOptionPane.showMessageDialog(null, "Cannot connect to MySQL.\n\n" + e.getMessage()
                        + "\n\nCheck that MySQL is running, the user/password in DB_USER and DB_PASS are right,\n"
                        + "and that mysql-connector-j.jar is added to your project.", "Database error", JOptionPane.ERROR_MESSAGE);
                System.exit(1);
            }
            app.setVisible(true);
        });
    }
}