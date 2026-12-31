import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import javax.imageio.ImageIO;

/**
 * 截图比对。由 tools/screens.sh 调用，不用编译：
 *   java tools/ScreenDiff.java check 基准目录 新图目录 差异图目录 名单
 *   java tools/ScreenDiff.java learn 基准目录 新图目录 名单
 *
 * check：基准图和新图逐个像素比。比的是像素，不是文件：同样的画面换一台机器压出来的文件可能不同。
 *   不一样的输出差异图，三格并排：基准、新图、新图压淡后把不一样的像素标成红色（名单里不看的行标成蓝色）。
 *   有不一样、缺图、多图时退出码 1。
 * learn：代码没改、隔几分钟再跑一遍测试之后用。两遍之间不一样的行记进名单，以后不看。
 *
 * 名单一行一条：图名、范围、原因（可不写）。范围写 y 的起止（如 381-403），那几行整行不看；写 * 是整张不比。
 * 按整行记是因为时间的字宽会变，后面的字跟着左右挪。# 开头是注释。
 */
public class ScreenDiff {
    static final int PAD = 12, GAP = 12;          // 记的时候上下各放宽几行；相隔不到几行的并成一段
    static final double WHOLE = 0.25;             // 一张图要不看的行超过这个比例，就整张不比

    final Map<String, List<int[]>> bands = new TreeMap<>();
    final Set<String> whole = new TreeSet<>();

    public static void main(String[] args) throws IOException {
        boolean check = args.length == 5 && args[0].equals("check"), learn = args.length == 4 && args[0].equals("learn");
        if (!check && !learn) { System.err.println("用法见 tools/screens.sh"); System.exit(2); }
        File base = new File(args[1]), fresh = new File(args[2]), list = new File(args[args.length - 1]);
        if (names(base).isEmpty()) { System.err.println("基准目录 " + base + " 里没有图。先跑测试，再执行 tools/screens.sh accept"); System.exit(2); }
        if (names(fresh).isEmpty()) { System.err.println("新图目录 " + fresh + " 里没有图。先跑 ./gradlew :app:testDebugUnitTest"); System.exit(2); }
        ScreenDiff d = new ScreenDiff();
        d.read(list);
        System.exit(check ? d.check(base, fresh, new File(args[3])) : d.learn(base, fresh, list));
    }

    int check(File base, File fresh, File out) throws IOException {
        Set<String> want = names(base), got = names(fresh);
        clear(out);
        List<String> changed = new ArrayList<>();
        int same = 0, skipped = 0, partly = 0;
        for (String name : want) {
            if (!got.contains(name)) continue;
            if (whole.contains(name)) { skipped++; continue; }
            if (bands.containsKey(name)) partly++;
            Result r = compare(new File(base, name + ".png"), new File(fresh, name + ".png"), name);
            if (r.count == 0 && !r.resized) { same++; continue; }
            out.mkdirs();
            ImageIO.write(r.picture(), "png", new File(out, name + ".png"));
            changed.add(name + "  " + r.note());
        }
        Set<String> missing = new TreeSet<>(want); missing.removeAll(got);
        Set<String> extra = new TreeSet<>(got); extra.removeAll(want);
        for (String line : changed) System.out.println("✗ 不一样  " + line);
        for (String name : missing) System.out.println("✗ 少了    " + name + "  基准里有，这次没存");
        for (String name : extra) System.out.println("✗ 多了    " + name + "  这次存了，基准里没有");
        boolean ok = changed.isEmpty() && missing.isEmpty() && extra.isEmpty();
        System.out.println((ok ? "· " : "✗ ") + "截图：基准 " + want.size() + " 张，一样 " + same + "，不一样 " + changed.size() + "，少 " + missing.size() + "，多 " + extra.size()
                + "；名单里整张不比的 " + skipped + " 张，有几行不看的 " + partly + " 张" + (ok ? "，通过" : "，没通过"));
        if (!changed.isEmpty()) System.out.println("差异图在 " + out + "（三格：基准、新图、标红的差异）");
        if (!missing.isEmpty()) System.out.println("少图多半是只跑了一部分测试，或有测试失败；要跑完整的 :app:testDebugUnitTest");
        if (!ok) System.out.println("确认是有意的改动后，执行 tools/screens.sh accept 换掉基准，并在评审里列出变了哪几张");
        return ok ? 0 : 1;
    }

    int learn(File base, File fresh, File list) throws IOException {
        List<String> lines = new ArrayList<>();
        Set<String> got = names(fresh);
        for (String name : names(base)) {
            if (!got.contains(name) || whole.contains(name)) continue;
            Result r = compare(new File(base, name + ".png"), new File(fresh, name + ".png"), name);
            if (r.count == 0 && !r.resized) continue;
            List<int[]> found = r.resized ? new ArrayList<>() : r.rowBands();
            int rows = 0;
            for (int[] b : found) rows += b[1] - b[0] + 1;
            for (int[] b : bands.getOrDefault(name, new ArrayList<>())) rows += b[1] - b[0] + 1;
            if (r.resized || rows > r.h * WHOLE) { lines.add(name + " *"); continue; }
            for (int[] b : found) lines.add(name + " " + b[0] + "-" + b[1]);
        }
        if (lines.isEmpty()) { System.out.println("· 两遍一样，名单不用加"); return 0; }
        Files.write(list.toPath(), (String.join("\n", lines) + "\n").getBytes(StandardCharsets.UTF_8), StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        for (String line : lines) System.out.println("+ " + line);
        System.out.println("名单加了 " + lines.size() + " 条：" + list + "。整张不比的（*）请在后面补上原因");
        return 0;
    }

    /** 逐个像素比，名单里不看的行跳过 */
    Result compare(File a, File b, String name) throws IOException {
        Result r = new Result();
        if (a.length() == b.length() && Arrays.equals(Files.readAllBytes(a.toPath()), Files.readAllBytes(b.toPath()))) return r;
        BufferedImage x = ImageIO.read(a), y = ImageIO.read(b);
        r.resized = x.getWidth() != y.getWidth() || x.getHeight() != y.getHeight();
        r.w = Math.max(x.getWidth(), y.getWidth()); r.h = Math.max(x.getHeight(), y.getHeight());
        r.old = pixels(x, r.w, r.h); r.now = pixels(y, r.w, r.h);
        r.masked = new boolean[r.h]; r.rows = new boolean[r.h];
        for (int[] band : bands.getOrDefault(name, new ArrayList<>())) for (int j = Math.max(0, band[0]); j <= Math.min(r.h - 1, band[1]); j++) r.masked[j] = true;
        for (int j = 0; j < r.h; j++) {
            if (r.masked[j]) continue;
            for (int i = 0, at = j * r.w; i < r.w; i++, at++) {
                if (r.old[at] == r.now[at]) continue;
                r.count++; r.rows[j] = true;
                r.left = Math.min(r.left, i); r.right = Math.max(r.right, i); r.top = Math.min(r.top, j); r.bottom = Math.max(r.bottom, j);
            }
        }
        return r;
    }

    static class Result {
        long count; boolean resized; int w, h, left = Integer.MAX_VALUE, top = Integer.MAX_VALUE, right = -1, bottom = -1;
        int[] old, now; boolean[] masked, rows;

        String note() {
            return count + " 个像素" + (count > 0 ? "，范围 x " + left + "–" + right + "、y " + top + "–" + bottom : "") + (resized ? "，图的尺寸变了" : "");
        }

        /** 三格并排：基准、新图、差异 */
        BufferedImage picture() {
            BufferedImage out = new BufferedImage(w * 3, h, BufferedImage.TYPE_INT_RGB);
            int[] third = new int[w * h];
            for (int j = 0; j < h; j++) for (int i = 0, at = j * w; i < w; i++, at++) {
                int faint = faint(now[at]);
                third[at] = masked[j] ? (faint & 0xC0C0FF) : old[at] == now[at] ? faint : 0xFF0000;
            }
            out.setRGB(0, 0, w, h, old, 0, w); out.setRGB(w, 0, w, h, now, 0, w); out.setRGB(2 * w, 0, w, h, third, 0, w);
            return out;
        }

        /** 不一样的行并成几段，上下放宽 */
        List<int[]> rowBands() {
            List<int[]> out = new ArrayList<>();
            for (int j = 0; j < h; j++) {
                if (!rows[j]) continue;
                int from = Math.max(0, j - PAD), to = Math.min(h - 1, j + PAD);
                if (!out.isEmpty() && from <= out.get(out.size() - 1)[1] + GAP) out.get(out.size() - 1)[1] = to;
                else out.add(new int[] { from, to });
            }
            return out;
        }
    }

    /** 透明的地方当白底；超出图的地方当黑 */
    static int[] pixels(BufferedImage img, int w, int h) {
        int[] out = new int[w * h];
        int iw = img.getWidth(), ih = img.getHeight();
        int[] row = new int[iw];
        for (int j = 0; j < ih; j++) {
            img.getRGB(0, j, iw, 1, row, 0, iw);
            for (int i = 0; i < iw; i++) {
                int c = row[i], a = c >>> 24;
                out[j * w + i] = a == 255 ? c & 0xFFFFFF
                        : ((c >> 16 & 255) * a + 255 * (255 - a)) / 255 << 16 | ((c >> 8 & 255) * a + 255 * (255 - a)) / 255 << 8 | ((c & 255) * a + 255 * (255 - a)) / 255;
            }
        }
        return out;
    }

    static int faint(int c) {
        int g = 255 - (255 - ((c >> 16 & 255) + (c >> 8 & 255) + (c & 255)) / 3) / 3;
        return g << 16 | g << 8 | g;
    }

    static Set<String> names(File dir) {
        Set<String> out = new TreeSet<>();
        File[] files = dir.listFiles((d, n) -> n.endsWith(".png"));
        if (files != null) for (File f : files) out.add(f.getName().substring(0, f.getName().length() - 4));
        return out;
    }

    void read(File list) throws IOException {
        if (!list.exists()) return;
        int no = 0;
        for (String line : Files.readAllLines(list.toPath(), StandardCharsets.UTF_8)) {
            no++;
            String[] cols = line.trim().split("\\s+");
            if (line.trim().isEmpty() || cols[0].startsWith("#")) continue;
            if (cols.length >= 2 && cols[1].equals("*")) { whole.add(cols[0]); continue; }
            if (cols.length < 2 || !cols[1].matches("\\d+-\\d+")) { System.err.println(list + ":" + no + " 看不懂，要写成「图名 起-止 原因」或「图名 * 原因」：" + line); System.exit(2); }
            String[] ends = cols[1].split("-");
            bands.computeIfAbsent(cols[0], k -> new ArrayList<>()).add(new int[] { Integer.parseInt(ends[0]), Integer.parseInt(ends[1]) });
        }
    }

    static void clear(File dir) {
        File[] old = dir.listFiles((d, n) -> n.endsWith(".png"));
        if (old != null) for (File f : old) f.delete();
    }
}
