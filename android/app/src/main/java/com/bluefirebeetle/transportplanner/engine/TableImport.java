package com.bluefirebeetle.transportplanner.engine;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;

/**
 * Reads a cargo table from pasted text, a CSV or Excel file, or the words found in a picture,
 * guesses which column is which and in what units, and turns the rows into cargo items.
 */
public final class TableImport {

    /** What a column holds. */
    public enum Field {
        IGNORE("Ignore"), DESC("Description"), QTY("Quantity"), L("Length"), W("Width"), H("Height"),
        DIMS("L × W × H"), KG("Weight per piece"), KG_TOTAL("Total weight of line"),
        STACK("Stackable (Y/N)"), MAXSTACK("Max stack"), TURN("Can turn (Y/N)"), CAP("Carry on top (kg)");

        public final String label;

        Field(String label) { this.label = label; }
    }

    /** Units of the size columns. */
    public enum SizeUnit {
        MM("mm", 0.1), CM("cm", 1), M("m", 100), IN("in", 2.54);
        public final String label;
        public final double toCm;

        SizeUnit(String label, double toCm) { this.label = label; this.toCm = toCm; }
    }

    /** One word or cell found in a picture, with its box in pixels. */
    public static final class Word {
        public final String text;
        public final double x0, y0, x1, y1;

        public Word(String text, double x0, double y0, double x1, double y1) {
            this.text = text; this.x0 = x0; this.y0 = y0; this.x1 = x1; this.y1 = y1;
        }

        double cx() { return (x0 + x1) / 2; }
        double cy() { return (y0 + y1) / 2; }
        double h() { return y1 - y0; }
    }

    /** The guess for a table: whether row 1 is a heading, what each column is, and the units. */
    public static final class Guess {
        public boolean header;
        /** Index of the heading row (rows above it, such as a title, are skipped); -1 when there is none. */
        public int headerRow = -1;
        public Field[] fields;
        public SizeUnit sizeUnit = SizeUnit.CM;
        public boolean tonnes;
        public String sizeReason = "";
    }

    /** One imported row, ready to become a cargo item (sizes in cm, weight per piece in kg). */
    public static final class Row {
        public String d = "";
        public double q = 1, l, w, h, kg, ms = 0, cap;
        public boolean st, rot = true, hasStack, hasTurn;
        public List<String> problems = new ArrayList<>();
        public String source = "";

        public boolean usable() { return q >= 1 && l > 0 && w > 0 && h > 0; }
    }

    /* ================================================================== text and files */

    /** Rows from pasted text or CSV. Tab, semicolon or comma separated; quotes allowed. */
    public static List<List<String>> parseDelimited(String text) {
        List<List<String>> rows = new ArrayList<>();
        if (text == null) return rows;
        String t = text.replace("\r\n", "\n").replace('\r', '\n');
        char sep = detectSeparator(t);
        List<String> row = new ArrayList<>();
        StringBuilder cell = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < t.length(); i++) {
            char ch = t.charAt(i);
            if (quoted) {
                if (ch == '"') {
                    if (i + 1 < t.length() && t.charAt(i + 1) == '"') { cell.append('"'); i++; } else quoted = false;
                } else cell.append(ch);
            } else if (ch == '"' && cell.toString().trim().isEmpty()) {
                quoted = true;
            } else if (ch == sep) {
                row.add(cell.toString().trim()); cell.setLength(0);
            } else if (ch == '\n') {
                row.add(cell.toString().trim()); cell.setLength(0);
                addRow(rows, row); row = new ArrayList<>();
            } else cell.append(ch);
        }
        row.add(cell.toString().trim());
        addRow(rows, row);
        return rows;
    }

    private static void addRow(List<List<String>> rows, List<String> row) {
        for (String s : row) if (!s.isEmpty()) { rows.add(row); return; }
    }

    private static char detectSeparator(String t) {
        int tabs = 0, semis = 0, commas = 0;
        String[] lines = t.split("\n");
        for (int i = 0; i < Math.min(lines.length, 20); i++) {
            String l = lines[i];
            for (int k = 0; k < l.length(); k++) {
                char c = l.charAt(k);
                if (c == '\t') tabs++; else if (c == ';') semis++; else if (c == ',') commas++;
            }
        }
        if (tabs > 0) return '\t';
        if (semis > 0 && semis >= commas / 2) return ';';
        if (commas > 0) return ',';
        return '\t';
    }

    /** Rows from the first worksheet of an .xlsx file. */
    public static List<List<String>> parseXlsx(InputStream in) throws Exception {
        Map<String, byte[]> parts = new HashMap<>();
        try (ZipInputStream zip = new ZipInputStream(in)) {
            ZipEntry e;
            while ((e = zip.getNextEntry()) != null) {
                String n = e.getName();
                if (n.equals("xl/sharedStrings.xml") || n.equals("xl/workbook.xml") || n.equals("xl/_rels/workbook.xml.rels") || n.startsWith("xl/worksheets/sheet")) {
                    ByteArrayOutputStream b = new ByteArrayOutputStream();
                    byte[] buf = new byte[8192];
                    int r;
                    while ((r = zip.read(buf)) > 0) b.write(buf, 0, r);
                    parts.put(n, b.toByteArray());
                }
            }
        }
        List<String> shared = new ArrayList<>();
        if (parts.containsKey("xl/sharedStrings.xml")) {
            Document d = xml(parts.get("xl/sharedStrings.xml"));
            NodeList sis = d.getElementsByTagNameNS("*", "si");
            for (int i = 0; i < sis.getLength(); i++) {
                NodeList ts = ((Element) sis.item(i)).getElementsByTagNameNS("*", "t");
                StringBuilder s = new StringBuilder();
                for (int k = 0; k < ts.getLength(); k++) s.append(ts.item(k).getTextContent());
                shared.add(s.toString());
            }
        }
        String sheet = firstSheetPath(parts);
        if (sheet == null) throw new IllegalArgumentException("No worksheet found in this file");
        Document d = xml(parts.get(sheet));
        TreeMap<Integer, TreeMap<Integer, String>> grid = new TreeMap<>();
        NodeList cs = d.getElementsByTagNameNS("*", "c");
        for (int i = 0; i < cs.getLength(); i++) {
            Element c = (Element) cs.item(i);
            String ref = c.getAttribute("r");
            String type = c.getAttribute("t");
            String val = "";
            if ("inlineStr".equals(type)) {
                NodeList ts = c.getElementsByTagNameNS("*", "t");
                StringBuilder s = new StringBuilder();
                for (int k = 0; k < ts.getLength(); k++) s.append(ts.item(k).getTextContent());
                val = s.toString();
            } else {
                NodeList vs = c.getElementsByTagNameNS("*", "v");
                if (vs.getLength() > 0) val = vs.item(0).getTextContent();
                if ("s".equals(type)) {
                    try { val = shared.get(Integer.parseInt(val.trim())); } catch (Exception ex) { val = ""; }
                } else if ("b".equals(type)) {
                    val = "1".equals(val.trim()) ? "Yes" : "No";
                } else if (!"str".equals(type) && !val.isEmpty()) {
                    val = cleanNumber(val);
                }
            }
            int[] rc = cellRef(ref);
            if (rc == null) continue;
            grid.computeIfAbsent(rc[0], k -> new TreeMap<>()).put(rc[1], val.trim());
        }
        List<List<String>> rows = new ArrayList<>();
        int maxCol = 0;
        for (TreeMap<Integer, String> r : grid.values()) if (!r.isEmpty()) maxCol = Math.max(maxCol, r.lastKey());
        for (TreeMap<Integer, String> r : grid.values()) {
            List<String> row = new ArrayList<>();
            for (int k = 0; k <= maxCol; k++) row.add(r.getOrDefault(k, ""));
            addRow(rows, row);
        }
        return dropEmptyColumns(rows);
    }

    private static String firstSheetPath(Map<String, byte[]> parts) throws Exception {
        try {
            Document wb = xml(parts.get("xl/workbook.xml"));
            Document rels = xml(parts.get("xl/_rels/workbook.xml.rels"));
            Element first = (Element) wb.getElementsByTagNameNS("*", "sheet").item(0);
            String rid = first.getAttributeNS("http://schemas.openxmlformats.org/officeDocument/2006/relationships", "id");
            if (rid.isEmpty()) rid = first.getAttribute("r:id");
            NodeList rs = rels.getElementsByTagNameNS("*", "Relationship");
            for (int i = 0; i < rs.getLength(); i++) {
                Element r = (Element) rs.item(i);
                if (r.getAttribute("Id").equals(rid)) {
                    String t = r.getAttribute("Target");
                    if (t.startsWith("/")) t = t.substring(1); else t = "xl/" + t;
                    if (parts.containsKey(t)) return t;
                }
            }
        } catch (Exception ignored) {
        }
        List<String> sheets = new ArrayList<>();
        for (String k : parts.keySet()) if (k.startsWith("xl/worksheets/sheet")) sheets.add(k);
        Collections.sort(sheets);
        return sheets.isEmpty() ? null : sheets.get(0);
    }

    private static Document xml(byte[] b) throws Exception {
        if (b == null) throw new IllegalArgumentException("missing part");
        DocumentBuilderFactory f = DocumentBuilderFactory.newInstance();
        f.setNamespaceAware(true);
        DocumentBuilder db = f.newDocumentBuilder();
        return db.parse(new ByteArrayInputStream(b));
    }

    private static int[] cellRef(String ref) {
        if (ref == null) return null;
        Matcher m = Pattern.compile("([A-Z]+)(\\d+)").matcher(ref.toUpperCase(Locale.US));
        if (!m.matches()) return null;
        int col = 0;
        for (char ch : m.group(1).toCharArray()) col = col * 26 + (ch - 'A' + 1);
        return new int[]{Integer.parseInt(m.group(2)) - 1, col - 1};
    }

    /** "12.000000001" from Excel becomes "12". */
    private static String cleanNumber(String v) {
        try {
            double d = Double.parseDouble(v.trim());
            double r = Math.round(d * 1e6) / 1e6;
            if (r == Math.rint(r) && Math.abs(r) < 1e15) return String.valueOf((long) r);
            return String.valueOf(r);
        } catch (Exception e) {
            return v;
        }
    }

    private static List<List<String>> dropEmptyColumns(List<List<String>> rows) {
        int cols = 0;
        for (List<String> r : rows) cols = Math.max(cols, r.size());
        boolean[] used = new boolean[cols];
        for (List<String> r : rows) for (int k = 0; k < r.size(); k++) if (!r.get(k).isEmpty()) used[k] = true;
        List<List<String>> out = new ArrayList<>();
        for (List<String> r : rows) {
            List<String> n = new ArrayList<>();
            for (int k = 0; k < cols; k++) if (used[k]) n.add(k < r.size() ? r.get(k) : "");
            out.add(n);
        }
        return out;
    }

    /* ================================================================== pictures */

    /**
     * Rebuilds rows and columns from the words found in a picture of a table.
     * Words on the same line become a row; words close together become one cell; cells are lined up
     * under the columns of the heading row (or the row with the most cells).
     */
    public static List<List<String>> fromWords(List<Word> words) {
        List<List<String>> out = new ArrayList<>();
        if (words == null || words.isEmpty()) return out;
        double[] hs = new double[words.size()];
        for (int i = 0; i < words.size(); i++) hs[i] = words.get(i).h();
        Arrays.sort(hs);
        double hMed = Math.max(1, hs[hs.length / 2]);

        // 1. rows: group by vertical centre
        List<Word> sorted = new ArrayList<>(words);
        Collections.sort(sorted, (a, b) -> Double.compare(a.cy(), b.cy()));
        List<List<Word>> rows = new ArrayList<>();
        List<Word> cur = new ArrayList<>();
        double cy = 0;
        for (Word w : sorted) {
            if (!cur.isEmpty() && Math.abs(w.cy() - cy) > hMed * 0.55) { rows.add(cur); cur = new ArrayList<>(); }
            cur.add(w);
            double s = 0;
            for (Word x : cur) s += x.cy();
            cy = s / cur.size();
        }
        if (!cur.isEmpty()) rows.add(cur);

        // 2. cells: join words in a row that are close together
        List<List<Word>> cellRows = new ArrayList<>();
        for (List<Word> r : rows) {
            Collections.sort(r, (a, b) -> Double.compare(a.x0, b.x0));
            List<Word> cells = new ArrayList<>();
            Word c = null;
            for (Word w : r) {
                if (c != null && w.x0 - c.x1 < hMed * 0.9 && !(isNumber(c.text) && isNumber(w.text) && w.x0 - c.x1 > hMed * 0.45)) {
                    c = new Word(c.text + " " + w.text, c.x0, Math.min(c.y0, w.y0), w.x1, Math.max(c.y1, w.y1));
                } else {
                    if (c != null) cells.add(c);
                    c = w;
                }
            }
            if (c != null) cells.add(c);
            cellRows.add(cells);
        }

        // 3. columns: anchor on the heading row if there is one, else on the row with most cells
        int anchorRow = -1;
        for (int i = 0; i < Math.min(3, cellRows.size()); i++) {
            int hits = 0;
            for (Word w : cellRows.get(i)) if (fieldFromHeader(w.text) != Field.IGNORE) hits++;
            if (hits >= 2) { anchorRow = i; break; }
        }
        if (anchorRow < 0) {
            int best = -1;
            for (int i = 0; i < cellRows.size(); i++) if (cellRows.get(i).size() > best) { best = cellRows.get(i).size(); anchorRow = i; }
        }
        List<double[]> cols = new ArrayList<>();
        for (Word w : cellRows.get(anchorRow)) cols.add(new double[]{w.x0, w.x1});
        // widen the anchors with cells from other rows that line up with them, and add columns the anchor row lacks
        for (List<Word> r : cellRows) {
            for (Word w : r) {
                int k = bestColumn(cols, w);
                if (k < 0) {
                    cols.add(new double[]{w.x0, w.x1});
                    Collections.sort(cols, (a, b) -> Double.compare(a[0], b[0]));
                }
            }
        }
        for (List<Word> r : cellRows) {
            String[] row = new String[cols.size()];
            Arrays.fill(row, "");
            for (Word w : r) {
                int k = bestColumn(cols, w);
                if (k < 0) k = nearestColumn(cols, w);
                row[k] = row[k].isEmpty() ? w.text : row[k] + " " + w.text;
            }
            addRow(out, new ArrayList<>(Arrays.asList(row)));
        }
        return dropEmptyColumns(out);
    }

    /** Column whose span overlaps the word the most (or contains its centre), or -1. */
    private static int bestColumn(List<double[]> cols, Word w) {
        int best = -1;
        double bo = 0;
        for (int k = 0; k < cols.size(); k++) {
            double[] c = cols.get(k);
            double ov = Math.min(c[1], w.x1) - Math.max(c[0], w.x0);
            boolean centre = w.cx() >= c[0] && w.cx() <= c[1];
            double score = ov > 0 ? ov : (centre ? 0.01 : 0);
            if (score > bo) { bo = score; best = k; }
        }
        return best;
    }

    private static int nearestColumn(List<double[]> cols, Word w) {
        int best = 0;
        double bd = Double.MAX_VALUE;
        for (int k = 0; k < cols.size(); k++) {
            double c = (cols.get(k)[0] + cols.get(k)[1]) / 2;
            double d = Math.abs(c - w.cx());
            if (d < bd) { bd = d; best = k; }
        }
        return best;
    }

    /* ================================================================== guessing */

    private static String norm(String s) {
        return s == null ? "" : s.toLowerCase(Locale.US).replaceAll("[^a-z0-9×*/ ]", " ").replaceAll("\\s+", " ").trim();
    }

    /** Which field a heading names, or IGNORE. */
    public static Field fieldFromHeader(String raw) {
        String s = norm(raw);
        if (s.isEmpty()) return Field.IGNORE;
        String sq = s.replace(" ", "");
        if (sq.matches(".*(lxwxh|l\\*w\\*h|l×w×h|lwh|dimension|dimensions|dims|size|sizes|measurement).*")) return Field.DIMS;
        if (s.matches(".*(max stack|stack height|max tier|tiers|max layers).*")) return Field.MAXSTACK;
        if (s.matches(".*(stackable|stack).*")) return Field.STACK;
        if (s.matches(".*(rotate|rotation|turn|orientation).*")) return Field.TURN;
        if (s.matches(".*(top load|on top|carry|load on top).*")) return Field.CAP;
        if (s.matches(".*(total).*") && s.matches(".*(weight|wt|kg|mass|ton|gross).*")) return Field.KG_TOTAL;
        if (s.matches(".*(weight|wt|kgs|kg|mass|gross|net|tons|tonnes|ton).*")) return Field.KG;
        if (s.matches(".*(qty|quantity|nos|no of|pcs|pieces|count|units|pkgs|number).*") || s.equals("no") || s.equals("n")) return Field.QTY;
        if (s.matches("(l|len|length|long)( .*)?") || s.matches(".*\\blength\\b.*")) return Field.L;
        if (s.matches("(w|wd|wid|width|b|breadth|wide)( .*)?") || s.matches(".*\\b(width|breadth)\\b.*")) return Field.W;
        if (s.matches("(h|ht|hgt|height|high)( .*)?") || s.matches(".*\\bheight\\b.*")) return Field.H;
        if (s.matches(".*(desc|description|item|name|material|cargo|package|packing|commodity|part|details|goods|product|type).*")) return Field.DESC;
        if (s.matches("(sl|sr|s no|sl no|sno|#)( .*)?")) return Field.IGNORE;
        return Field.IGNORE;
    }

    private static final Pattern NUM = Pattern.compile("-?\\d[\\d,]*(\\.\\d+)?|-?\\.\\d+");
    private static final Pattern DIMS = Pattern.compile("(\\d[\\d.,]*)\\s*[x×X*]\\s*(\\d[\\d.,]*)\\s*[x×X*]\\s*(\\d[\\d.,]*)");

    public static boolean isNumber(String s) {
        if (s == null) return false;
        String t = s.trim().replaceAll("(?i)\\s*(mm|cm|m|kg|kgs|t|ton|tons|pcs|nos|in)$", "");
        return t.matches("-?[\\d,]*\\.?\\d+") && !t.isEmpty();
    }

    /** First number in a cell; handles 1,800 and 1.800,5 and "220 cm". NaN when none. */
    public static double number(String s) {
        if (s == null) return Double.NaN;
        String t = s.trim();
        // decimal comma like 1,5 or 2,75 (but not 1,800)
        if (t.matches("-?\\d+,\\d{1,2}(\\D.*)?") ) t = t.replaceFirst(",", ".");
        Matcher m = NUM.matcher(t);
        if (!m.find()) return Double.NaN;
        String n = m.group().replace(",", "");
        try { return Double.parseDouble(n); } catch (Exception e) { return Double.NaN; }
    }

    private static double[] dims(String s) {
        if (s == null) return null;
        Matcher m = DIMS.matcher(s);
        if (!m.find()) return null;
        return new double[]{number(m.group(1)), number(m.group(2)), number(m.group(3))};
    }

    private static boolean isYesNo(String s) {
        String t = norm(s);
        return t.matches("y|n|yes|no|true|false|ok|not stackable|non stackable|stackable");
    }

    private static boolean yes(String s) {
        String t = norm(s);
        return t.matches("y|yes|true|ok|1|stackable|allowed");
    }

    /** Guess heading, column meanings and units. */
    public static Guess guess(List<List<String>> rows) {
        Guess g = new Guess();
        int cols = 0;
        for (List<String> r : rows) cols = Math.max(cols, r.size());
        g.fields = new Field[cols];
        Arrays.fill(g.fields, Field.IGNORE);
        if (rows.isEmpty()) return g;

        // heading row? look at the first few rows (a title may sit above the table)
        Field[] fromHead = null;
        for (int ri = 0; ri < Math.min(6, rows.size()) && fromHead == null; ri++) {
            List<String> row = rows.get(ri);
            int hits = 0, textCells = 0;
            Field[] fh = new Field[cols];
            Arrays.fill(fh, Field.IGNORE);
            for (int k = 0; k < row.size(); k++) {
                String c = row.get(k);
                if (c.isEmpty()) continue;
                if (!isNumber(c) && dims(c) == null) textCells++;
                Field f = fieldFromHeader(c);
                if (f != Field.IGNORE) {
                    boolean dup = false;
                    for (Field x : fh) if (x == f) dup = true;
                    if (!dup) { fh[k] = f; hits++; }
                }
            }
            if (hits >= 2 && textCells >= 2) { fromHead = fh; g.headerRow = ri; }
        }
        g.header = fromHead != null;
        if (g.header) {
            g.fields = fromHead;
            // a description column that the heading did not name: the first mostly-text column
            boolean hasDesc = false;
            for (Field f : g.fields) if (f == Field.DESC) hasDesc = true;
            if (!hasDesc) for (int k = 0; k < cols; k++) {
                if (g.fields[k] == Field.IGNORE && mostlyText(rows, k, g.headerRow + 1)) { g.fields[k] = Field.DESC; break; }
            }
        } else {
            guessByContent(rows, g);
        }
        guessUnits(rows, g);
        return g;
    }

    private static boolean mostlyText(List<List<String>> rows, int k, int from) {
        int text = 0, n = 0;
        for (int i = from; i < rows.size(); i++) {
            String c = k < rows.get(i).size() ? rows.get(i).get(k) : "";
            if (c.isEmpty()) continue;
            n++;
            if (!isNumber(c) && dims(c) == null && !isYesNo(c)) text++;
        }
        return n > 0 && text * 2 >= n;
    }

    /** No heading: description = first text column; numbers in the usual order Qty, L, W, H, Weight. */
    private static void guessByContent(List<List<String>> rows, Guess g) {
        int cols = g.fields.length;
        List<Integer> numeric = new ArrayList<>();
        List<Integer> yn = new ArrayList<>();
        boolean desc = false;
        for (int k = 0; k < cols; k++) {
            int nNum = 0, nDims = 0, nYn = 0, n = 0;
            for (List<String> r : rows) {
                String c = k < r.size() ? r.get(k) : "";
                if (c.isEmpty()) continue;
                n++;
                if (dims(c) != null) nDims++; else if (isNumber(c)) nNum++; else if (isYesNo(c)) nYn++;
            }
            if (n == 0) continue;
            if (nDims * 2 >= n) g.fields[k] = Field.DIMS;
            else if (nNum * 2 >= n) numeric.add(k);
            else if (nYn * 2 >= n) yn.add(k);
            else if (!desc) { g.fields[k] = Field.DESC; desc = true; }
        }
        boolean hasDims = false;
        for (Field f : g.fields) if (f == Field.DIMS) hasDims = true;
        // a first numeric column of small whole numbers counting 1,2,3... is a serial number
        if (!numeric.isEmpty() && isSerial(rows, numeric.get(0))) numeric.remove(0);
        Field[] order;
        if (hasDims) order = new Field[]{Field.QTY, Field.KG, Field.MAXSTACK, Field.CAP};
        else if (numeric.size() == 4) order = new Field[]{Field.L, Field.W, Field.H, Field.KG};
        else order = new Field[]{Field.QTY, Field.L, Field.W, Field.H, Field.KG, Field.MAXSTACK, Field.CAP};
        for (int i = 0; i < numeric.size() && i < order.length; i++) g.fields[numeric.get(i)] = order[i];
        Field[] ynOrder = {Field.STACK, Field.TURN};
        for (int i = 0; i < yn.size() && i < ynOrder.length; i++) g.fields[yn.get(i)] = ynOrder[i];
    }

    private static boolean isSerial(List<List<String>> rows, int k) {
        if (rows.size() < 2) return false;
        int expect = -1;
        for (List<String> r : rows) {
            double v = number(k < r.size() ? r.get(k) : "");
            if (Double.isNaN(v) || v != Math.rint(v)) return false;
            if (expect < 0) expect = (int) v;
            if ((int) v != expect) return false;
            expect++;
        }
        return true;
    }

    private static void guessUnits(List<List<String>> rows, Guess g) {
        // from headings
        if (g.header) {
            for (int k = 0; k < g.fields.length; k++) {
                Field f = g.fields[k];
                List<String> hr = rows.get(g.headerRow);
                String h = " " + norm(k < hr.size() ? hr.get(k) : "") + " ";
                if (f == Field.L || f == Field.W || f == Field.H || f == Field.DIMS) {
                    if (h.contains(" mm ")) { g.sizeUnit = SizeUnit.MM; g.sizeReason = "from the heading"; }
                    else if (h.contains(" cm ")) { g.sizeUnit = SizeUnit.CM; g.sizeReason = "from the heading"; }
                    else if (h.contains(" m ") || h.contains(" mtr ") || h.contains(" meter ") || h.contains(" metre ")) { g.sizeUnit = SizeUnit.M; g.sizeReason = "from the heading"; }
                    else if (h.contains(" in ") || h.contains(" inch ")) { g.sizeUnit = SizeUnit.IN; g.sizeReason = "from the heading"; }
                }
                if ((f == Field.KG || f == Field.KG_TOTAL) && h.matches(".* (t|ton|tons|tonnes|mt) .*") && !h.contains(" kg ")) g.tonnes = true;
            }
            if (!g.sizeReason.isEmpty()) return;
        }
        // from the cells themselves ("1200 mm") or the size of the numbers
        List<Double> vals = new ArrayList<>();
        boolean fractional = false;
        for (int i = g.header ? g.headerRow + 1 : 0; i < rows.size(); i++) {
            List<String> r = rows.get(i);
            for (int k = 0; k < g.fields.length && k < r.size(); k++) {
                Field f = g.fields[k];
                String c = r.get(k);
                String lc = c.toLowerCase(Locale.US);
                if (f == Field.L || f == Field.W || f == Field.H || f == Field.DIMS) {
                    if (lc.matches(".*\\d\\s*mm.*")) { g.sizeUnit = SizeUnit.MM; g.sizeReason = "from the cells"; return; }
                    if (lc.matches(".*\\d\\s*cm.*")) { g.sizeUnit = SizeUnit.CM; g.sizeReason = "from the cells"; return; }
                    if (lc.matches(".*\\d\\s*m\\b.*")) { g.sizeUnit = SizeUnit.M; g.sizeReason = "from the cells"; return; }
                    double[] d = f == Field.DIMS ? dims(c) : null;
                    if (d != null) for (double x : d) { vals.add(x); if (x != Math.rint(x)) fractional = true; }
                    else { double x = number(c); if (!Double.isNaN(x)) { vals.add(x); if (x != Math.rint(x)) fractional = true; } }
                }
            }
        }
        if (vals.isEmpty()) return;
        double max = 0;
        for (double v : vals) max = Math.max(max, v);
        if (max > 1500) { g.sizeUnit = SizeUnit.MM; g.sizeReason = "the sizes are large, so they look like mm"; }
        else if (max <= 15 && fractional) { g.sizeUnit = SizeUnit.M; g.sizeReason = "the sizes are small with decimals, so they look like metres"; }
        else { g.sizeUnit = SizeUnit.CM; g.sizeReason = "the sizes look like cm"; }
    }

    /* ================================================================== converting */

    /** Turns table rows into cargo rows using the chosen columns and units. */
    public static List<Row> convert(List<List<String>> rows, Guess g) {
        List<Row> out = new ArrayList<>();
        for (int i = g.header ? g.headerRow + 1 : 0; i < rows.size(); i++) {
            List<String> r = rows.get(i);
            // rows with no numbers at all are titles or notes, not cargo
            boolean anyNumber = false;
            for (String c : r) if (!Double.isNaN(number(c))) anyNumber = true;
            if (!anyNumber) continue;
            Row x = new Row();
            x.source = String.join("  |  ", r);
            boolean qtySet = false, kgSet = false, totalKg = false;
            double total = 0;
            boolean anything = false;
            for (int k = 0; k < g.fields.length && k < r.size(); k++) {
                String c = r.get(k);
                if (c.isEmpty()) continue;
                double n = number(c);
                switch (g.fields[k]) {
                    case DESC: x.d = x.d.isEmpty() ? c : x.d + " " + c; anything = true; break;
                    case QTY: if (!Double.isNaN(n)) { x.q = Math.round(n); qtySet = true; anything = true; } break;
                    case L: if (!Double.isNaN(n)) { x.l = n * g.sizeUnit.toCm; anything = true; } break;
                    case W: if (!Double.isNaN(n)) { x.w = n * g.sizeUnit.toCm; anything = true; } break;
                    case H: if (!Double.isNaN(n)) { x.h = n * g.sizeUnit.toCm; anything = true; } break;
                    case DIMS: {
                        double[] d = dims(c);
                        if (d != null) { x.l = d[0] * g.sizeUnit.toCm; x.w = d[1] * g.sizeUnit.toCm; x.h = d[2] * g.sizeUnit.toCm; anything = true; }
                        break;
                    }
                    case KG: if (!Double.isNaN(n)) { x.kg = n * (g.tonnes ? 1000 : 1); kgSet = true; anything = true; } break;
                    case KG_TOTAL: if (!Double.isNaN(n)) { total = n * (g.tonnes ? 1000 : 1); totalKg = true; anything = true; } break;
                    case STACK: x.st = yes(c) || (!Double.isNaN(n) && n > 1); x.hasStack = true; if (!Double.isNaN(n) && n > 1) x.ms = n; break;
                    case MAXSTACK: if (!Double.isNaN(n)) { x.ms = n; if (n > 1) x.st = true; x.hasStack = true; } break;
                    case TURN: x.rot = yes(c); x.hasTurn = true; break;
                    case CAP: if (!Double.isNaN(n)) x.cap = n * (g.tonnes ? 1000 : 1); break;
                    default: break;
                }
            }
            if (!anything) continue;
            // skip a repeated heading or a totals line
            boolean totalLine = false;
            for (String c : r) if (norm(c).matches("(grand |sub ?)?totals?( .*)?")) totalLine = true;
            if (totalLine && !(x.l > 0)) continue;
            if (totalKg && !kgSet) x.kg = x.q > 0 ? total / x.q : total;
            if (!qtySet) x.q = 1;
            if (x.d.isEmpty()) x.d = "Item " + (out.size() + 1);
            x.l = round2(x.l); x.w = round2(x.w); x.h = round2(x.h); x.kg = round2(x.kg);
            if (!(x.l > 0) || !(x.w > 0) || !(x.h > 0)) x.problems.add("size missing");
            if (!(x.kg > 0)) x.problems.add("weight missing");
            if (x.q < 1) x.problems.add("quantity missing");
            out.add(x);
        }
        return out;
    }

    private static double round2(double v) { return Math.round(v * 100) / 100.0; }
}
