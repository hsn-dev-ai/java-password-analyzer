import java.io.*;
import java.nio.file.*;
import java.security.SecureRandom;
import java.util.*;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;
public class Main {
    static final Console console = System.console();
    static final Scanner input = new Scanner(System.in);
    static final PasswordChecker checker = new PasswordChecker();
    static final PasswordGenerator generator = new PasswordGenerator(checker);
    static final List<Result> results = new ArrayList<>();
    static String ask(String prompt) {
        System.out.print(prompt);
        return console != null ? console.readLine() : input.nextLine();
    }
    static String secret() {
        if(console == null) throw new IllegalArgumentException("Run in a terminal for hidden password input.");
        System.out.print("Enter password (hidden): ");
        char[] p=console.readPassword();
        if(p==null) throw new IllegalArgumentException("No input");
        String s=new String(p);
        Arrays.fill(p,'\0');
        return s;
    }
    static int number(String prompt,int min,int max,int def) {
        String s=ask(prompt);
        int n=s.isBlank()?def:Integer.parseInt(s);
        if(n<min||n>max) throw new IllegalArgumentException("Number outside allowed range");
        return n;
    }
    static boolean yes(String p) {
        String s=ask(p).trim();
        if(!s.equalsIgnoreCase("y")&&!s.equalsIgnoreCase("n")) throw new IllegalArgumentException("Enter y or n");
        return s.equalsIgnoreCase("y");
    }
    static void show(Result r) {
        System.out.printf("Score: %d / 100  Level: %s  Estimated entropy: %.1f bits%n",r.score(),r.level(),r.entropy());
        for (String reason : r.reasons()) System.out.println(reason);
    }
    public static void main(String[] args) {
        System.setProperty("java.awt.headless", "true");
        while(true) {
            try {
                switch(ask("\n=== Password Tool ===\n1) Check a password\n2) Generate passwords\n3) Check a file of passwords\n4) Compare passwords\n5) Statistics and charts\n6) Export results\n0) Exit\nChoice: ")) {
                    case "0": return;
                    case "1": {
                        Result r=checker.check(secret(),"Checked");
                        results.add(r);
                        show(r);
                        break;
                    }
                    case "2": {
                        boolean phrase=yes("Passphrase mode? (y/n): ");
                        int length=16;
                        String pool="";
                        if(!phrase){
                            length=number("Length (8-64) [16]: ",8,64,16);
                            for(int i=0;i<4;i++) if(yes("Include "+Config.NAMES[i]+"? (y/n): ")) pool+=i;
                        }
                        boolean exclude=!phrase&&yes("Exclude look-alikes? (y/n): ");
                        int count=number("How many: ",1,1000,1);
                        for(int i=0;i<count;i++){
                            String p=phrase?generator.phrase():generator.generate(length,pool,exclude);
                            Result r=checker.check(p,"Generated");
                            results.add(r);
                            System.out.println(p+"  "+r.score()+" / 100  "+r.level());
                        }
                        break;
                    }
                    case "3": {
                        Path path=Path.of(ask("File path: "));
                        String group=ask("Dataset label (e.g. Common or Hand-made): ");
                        List<Result> batch=new ArrayList<>();
                        try(BufferedReader reader=Files.newBufferedReader(path)){
                            String line;
                            while((line=reader.readLine())!=null) if(!line.isBlank()) batch.add(checker.check(line,group));
                        }
                        if(batch.isEmpty()) throw new IllegalArgumentException("No passwords in file");
                        results.addAll(batch);
                        for (int a = 0; a < batch.size(); a++) {
                            for (int b = a + 1; b < batch.size(); b++) {
                                if (batch.get(b).score() > batch.get(a).score()) Collections.swap(batch, a, b);
                            }
                        }
                        int i=0;
                        for(Result r:batch) System.out.printf("Rank %d: [length %d] %d %s%n",++i,r.length(),r.score(),r.level());
                        break;
                    }
                    case "4": {
                        int n=number("How many: ",2,100,2);
                        for(int i=1;i<=n;i++){
                            Result r=checker.check(secret(),"Compared");
                            results.add(r);
                            System.out.println("Password "+i);
                            show(r);
                        }
                        break;
                    }
                    case "5": Stats.print(results);
                    Charts.save(results);
                    break;
                    case "6": Export.save(results);
                    break;
                    default: System.out.println("Invalid menu choice");
                }
            }
            catch(NoSuchElementException e){
                return;
            }
            catch(Exception e){
                System.out.println("Unable to complete operation: "+(e instanceof IllegalArgumentException && !(e instanceof NumberFormatException)?e.getMessage():"check input or file access"));
            }
        }
    }
}
class Config {
    static final String[] POOLS={
        "abcdefghijklmnopqrstuvwxyz","ABCDEFGHIJKLMNOPQRSTUVWXYZ","0123456789","!\"#$%&'()*+,-./:;<=>?@[\\]^_`{|}~"
    }
    ;
    static final String[] NAMES={
        "lowercase","uppercase","digits","symbols"
    }
    ;
    static final String[] LEVELS={
        "Very weak","Weak","Fair","Strong","Very strong"
    }
    ;
    static final String[] WEAK={
        "Common password","Few distinct characters","Substituted common word","Keyboard run","Sequence","Repeated character","Year pattern","Only letters or digits"
    }
    ;
    static final double LENGTH=2.5, TYPE=7.5, DISTINCT=15, BONUS=15;
    static final int[] PENALTIES={
        40,15,10,10,5,10
    }
    ;
    static String level(int score){
        return LEVELS[Math.min(4,score/20)];
    }
}
class Result {
    private int score, length;
    private double entropy;
    private List<String> reasons;
    private Set<String> weak;
    private String group;
    Result(int score, int length, double entropy, List<String> reasons, Set<String> weak, String group) {
        this.score = score;
        this.length = length;
        this.entropy = entropy;
        this.reasons = reasons;
        this.weak = weak;
        this.group = group;
    }
    int score() {
        return score;
    }
    int length() {
        return length;
    }
    double entropy() {
        return entropy;
    }
    List<String> reasons() {
        return reasons;
    }
    Set<String> weak() {
        return weak;
    }
    String group() {
        return group;
    }
    String level() {
        return Config.level(score);
    }
}
class PasswordChecker {
    private final Set<String> common=new HashSet<>(List.of("password","password1","123456","12345678","qwerty","qwerty123","admin","letmein","welcome","iloveyou","abc123","monkey","dragon","football","123456789","111111"));
    PasswordChecker(){
    }
    static String normalize(String s){
        return s.toLowerCase(Locale.ROOT).replace('@','a').replace('0','o').replace('$','s').replace('5','s').replace('3','e').replace('1','i').replace('7','t');
    }
    static boolean digit(char c) {
        return c >= '0' && c <= '9';
    }
    static boolean letter(char c) {
        return c >= 'a' && c <= 'z';
    }
    static boolean sequence(String p) {
        p = p.toLowerCase(Locale.ROOT);
        for (int i = 0; i + 3 < p.length(); i++) {
            char a = p.charAt(i), b = p.charAt(i+1), c = p.charAt(i+2), d = p.charAt(i+3);
            boolean sameType = (letter(a) && letter(b) && letter(c) && letter(d)) || (digit(a) && digit(b) && digit(c) && digit(d));
            int step = b - a;
            if (sameType && Math.abs(step) == 1 && c-b == step && d-c == step) return true;
        }
        return false;
    }
    Result check(String p, String group) {
        if (p.isEmpty()) throw new IllegalArgumentException("Empty password");
        int n = p.length(), types = 0, pool = 0;
        Set<Character> unique = new HashSet<>();
        for (char c : p.toCharArray()) unique.add(c);
        int distinct = unique.size();
        for (String chars : Config.POOLS) {
            for (char c : p.toCharArray()) {
                if (chars.indexOf(c) >= 0) {
                    types++;
                    pool += chars.length();
                    break;
                }
            }
        }
        List<String> reasons = new ArrayList<>();
        Set<String> weak = new LinkedHashSet<>();
        double lengthPoints = Math.min(40, n * Config.LENGTH);
        double typePoints = types * Config.TYPE;
        double distinctPoints = Config.DISTINCT * distinct / n;
        double bonus = n >= 14 && distinct >= 8 ? Config.BONUS : 0;
        double score = lengthPoints + typePoints + distinctPoints + bonus;
        reasons.add(String.format("+%.1f length; +%.1f types; +%.1f distinct; +%.1f bonus", lengthPoints, typePoints, distinctPoints, bonus));
        String lower = p.toLowerCase(Locale.ROOT), norm = normalize(p);
        boolean[] matches = new boolean[6];
        for (String word : common) {
            boolean letters = true;
            for (char c : word.toCharArray()) if (!letter(c)) letters = false;
            if (letters && word.length() >= 4 && !norm.equals(lower) && norm.contains(word)) matches[0] = true;
        }
        for (String run : new String[]{"qwerty", "asdf", "1qaz", "zxcv"}) if (lower.contains(run)) matches[1] = true;
        matches[2] = sequence(p);
        boolean onlyLetters = true, onlyDigits = true;
        for (int i = 0; i < n; i++) {
            char c = lower.charAt(i);
            if (!letter(c)) onlyLetters = false;
            if (!digit(c)) onlyDigits = false;
            if (i+2 < n && p.charAt(i) == p.charAt(i+1) && p.charAt(i) == p.charAt(i+2)) matches[3] = true;
            if (i+3 < n && (p.startsWith("19", i) || p.startsWith("20", i)) && digit(p.charAt(i+2)) && digit(p.charAt(i+3))) matches[4] = true;
        }
        matches[5] = onlyLetters || onlyDigits;
        for (int i = 0; i < matches.length; i++) {
            if (matches[i]) {
                score -= Config.PENALTIES[i];
                weak.add(Config.WEAK[i+2]);
                reasons.add("-" + Config.PENALTIES[i] + " " + Config.WEAK[i+2]);
            }
        }
        if (common.contains(lower)) {
            score = Math.min(score, 10);
            weak.add(Config.WEAK[0]);
            reasons.add("Cap 10: common password");
        }
        if (distinct < 5) {
            score = Math.min(score, 15);
            weak.add(Config.WEAK[1]);
            reasons.add("Cap 15: few distinct characters");
        }
        double entropy = pool == 0 ? 0 : n * Math.log(pool) / Math.log(2);
        return new Result((int)Math.round(Math.max(0, Math.min(100, score))), n, entropy, reasons, weak, group);
    }
}
class PasswordGenerator {
    private final SecureRandom random=new SecureRandom();
    private final PasswordChecker checker;
    PasswordGenerator(PasswordChecker c){
        checker=c;
    }
    String generate(int n,String selected,boolean exclude){
        if(selected.isEmpty())throw new IllegalArgumentException("Choose at least one type");
        List<String> pools=new ArrayList<>();
        String all="";
        for(char c:selected.toCharArray()){
            String s=Config.POOLS[c-'0'];
            if(exclude)s=s.replace("0", "").replace("O", "").replace("1", "").replace("l", "").replace("I", "");
            pools.add(s);
            all+=s;
        }
        for(int attempt=0;attempt<2000;attempt++){
            List<Character> chars=new ArrayList<>();
            for(String s:pools)chars.add(s.charAt(random.nextInt(s.length())));
            while(chars.size()<n)chars.add(all.charAt(random.nextInt(all.length())));
            Collections.shuffle(chars,random);
            StringBuilder b=new StringBuilder();
            for (char c : chars) b.append(c);
            String p=b.toString();
            if(checker.check(p,"Generated").score()>=60)return p;
        }
        throw new IllegalArgumentException("Cannot reach Strong with these settings; increase length or variety");
    }
    String phrase(){
        String[] words="river cloud maple stone amber ocean meadow silver garden forest winter summer breeze lantern mountain coral velvet thunder cedar willow violet copper island sunset".split(" ");
        for(int a=0;a<2000;a++){
            StringJoiner j=new StringJoiner("-");
            for(int i=0;i<4;i++)j.add(words[random.nextInt(words.length)]);
            String p=j+"-"+random.nextInt(100);
            if(checker.check(p,"Generated").score()>=60)return p;
        }
        throw new IllegalArgumentException("Could not generate passphrase");
    }
}
class Stats {
    static void require(List<Result> r){
        if(r.isEmpty())throw new IllegalArgumentException("No results yet");
    }
    static double quantile(int[] a,double q){
        double i=q*(a.length-1);
        int lo=(int)i,hi=(int)Math.ceil(i);
        return a[lo]+(a[hi]-a[lo])*(i-lo);
    }
    static void print(List<Result> r) {
        require(r);
        int[] scores = new int[r.size()];
        int[] counts = new int[5];
        double sum = 0;
        for (int i = 0; i < r.size(); i++) {
            scores[i] = r.get(i).score();
            sum += scores[i];
            counts[Math.min(4, scores[i]/20)]++;
        }
        Arrays.sort(scores);
        System.out.printf("Count %d, mean %.2f, median %.2f, min %d, max %d%n", scores.length, sum/scores.length, quantile(scores,.5), scores[0], scores[scores.length-1]);
        for (int i = 0; i < counts.length; i++) System.out.println(Config.LEVELS[i] + ": " + counts[i]);
    }
}
class Export {
    static void save(List<Result> r)throws IOException{
        Stats.require(r);
        Files.createDirectories(Path.of("outputs"));
        try(PrintWriter w=new PrintWriter(Files.newBufferedWriter(Path.of("outputs/results.csv")))){
            w.println("ID,Length,Score,Level,Entropy");
            int i=0;
            for(Result x:r)w.printf(Locale.ROOT,"%d,%d,%d,%s,%.2f%n",++i,x.length(),x.score(),x.level(),x.entropy());
        }
        System.out.println("Saved outputs/results.csv");
    }
}
class Charts {
    static void save(List<Result> r)throws IOException{
        Stats.require(r);
        Files.createDirectories(Path.of("outputs"));
        int[] levels=new int[5],hist=new int[10],weak=new int[8];
        for(Result x:r){
            levels[Math.min(4,x.score()/20)]++;
            hist[Math.min(9,x.score()/10)]++;
            for(int i=0;i<8;i++)if(x.weak().contains(Config.WEAK[i]))weak[i]++;
        }
        bars("strength_levels",Config.LEVELS,levels);
        bars("score_histogram",new String[]{"0-9","10-19","20-29","30-39","40-49","50-59","60-69","70-79","80-89","90-100"},hist);
        bars("weak_patterns",Config.WEAK,weak);
        BufferedImage im=image();
        Graphics2D g=setup(im,"Length against score");
        int max=1;
        for (Result x : r) max=Math.max(max,x.length());
        g.drawString("Length (0 to "+max+")",350,510);
        g.drawString("Score 100",10,75);
        g.drawString("0",45,465);
        for(Result x:r)g.fillOval(70+(int)(800.0*x.length()/max),460-4*x.score(),5,5);
        finish(im,g,"length_scatter");
        im=image();
        g=setup(im,"Scores by dataset (box plot)");
        Map<String,List<Integer>> groups=new LinkedHashMap<>();
        for(Result x:r) {
            if(!groups.containsKey(x.group())) groups.put(x.group(),new ArrayList<Integer>());
            groups.get(x.group()).add(x.score());
        }
        int i=0;
        for(Map.Entry<String,List<Integer>> e:groups.entrySet()){
            int[] a=new int[e.getValue().size()];
            for(int j=0;j<a.length;j++) a[j]=e.getValue().get(j);
            Arrays.sort(a);
            int x=70+(int)((i+.5)*800/groups.size()),q1=460-(int)(4*Stats.quantile(a,.25)),q3=460-(int)(4*Stats.quantile(a,.75)),med=460-(int)(4*Stats.quantile(a,.5));
            g.drawLine(x,460-4*a[0],x,460-4*a[a.length-1]);
            g.setColor(Color.WHITE);
            g.fillRect(x-20,q3,40,Math.max(1,q1-q3));
            g.setColor(Color.BLUE);
            g.drawRect(x-20,q3,40,Math.max(1,q1-q3));
            g.drawLine(x-20,med,x+20,med);
            g.drawString(e.getKey(),x-25,485);
            i++;
        }
        finish(im,g,"dataset_boxplot");
        System.out.println("Five charts saved in outputs");
    }
    static BufferedImage image(){
        return new BufferedImage(1000,540,BufferedImage.TYPE_INT_RGB);
    }
    static Graphics2D setup(BufferedImage im,String title){
        Graphics2D g=im.createGraphics();
        g.setColor(Color.WHITE);
        g.fillRect(0,0,1000,540);
        g.setColor(Color.BLACK);
        g.drawString(title,70,30);
        g.drawLine(70,60,70,460);
        g.drawLine(70,460,900,460);
        g.setColor(Color.BLUE);
        return g;
    }
    static void bars(String name,String[] labels,int[] a)throws IOException{
        BufferedImage im=image();
        Graphics2D g=setup(im,name.replace('_',' '));
        int max=1;
        for(int value:a) max=Math.max(max,value);
        int step=800/a.length;
        for(int i=0;i<a.length;i++){
            int h=(int)(380.0*a[i]/max),x=75+i*step;
            g.fillRect(x,460-h,step-15,h);
            g.drawString(""+a[i],x,455-h);
            g.rotate(-Math.PI/4,x,475);
            g.drawString(labels[i],x,475);
            g.rotate(Math.PI/4,x,475);
        }
        finish(im,g,name);
    }
    static void finish(BufferedImage im,Graphics2D g,String name)throws IOException{
        g.dispose();
        ImageIO.write(im,"png",Path.of("outputs",name+".png").toFile());
    }
}
