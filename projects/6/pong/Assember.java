import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Scanner;

public class Assember {
    //作为符号表的哈希字典
    static HashMap<String, Integer> map; 
    static int VarNumber;
    //合适的字符文件
    static HashSet<Character> used;
    static HashMap<String, String> DCodeUsed; //其实是DCodeComp,没改成
    static HashMap<String, String> DCodeDest; 
    static HashMap<String, String> DCodeJump;

    //便于寻找并处理静态变量
    static String [] args;
    static int staticVarNum;


    //读取两遍代码,第一遍构建符号表
    //第二遍才是借助符号表来创建文件
    /**
     * @param args
     * @throws Exception
     */
    public static void main(String[] args) throws Exception{

        Assember.args = args;
        //对传入的第一个参数来进行处理,由此定位文件
        if (args.length != 1) {
            System.err.println("参数个数错误，需要输入一个参数表示此文件的位置");
        }
        File file = new File(args[0]);
        if (!file.exists()) {
            System.err.println("没有此文件");
            throw new Exception();
        }

        //一切准备初始化
        Init_();

        //第一遍读取文件，构建字符表
        Scanner sc = new Scanner(file);
        int lineCount = 0;     //定位当前处理的原文件的位置，方便后续返回报错
        int codeCount = -1;     //符号表里处理符号的方式
        String codeLine;

        //一行一行地截取文件里的内容
        while (sc.hasNextLine()) {
            codeLine = sc.nextLine();

            codeLine = codeLine.split("//")[0];   //去除注释部分的代码
            lineCount++;
            //简单的断点调试罢了

            // if (codeCount >= 4520 && codeCount <= 4526) {
            //     System.out.println(codeLine);
            // }

            //唉，我直接清除两边的空格这些东西
            codeLine = codeLine.strip();
            if (codeLine.length() == 0) continue;   //这是直接的，一行只有空格的情况
            if (codeLine.startsWith("//")) continue;    //这是注释的情况
            if (codeLine.startsWith("@")) {  //这是A指令
                codeCount++;
                //去除@符号，构造变量的字符表
                codeLine = codeLine.substring(1, codeLine.length());
                MakeMap(codeLine, codeCount, 1, lineCount);
                continue;
            }
            if (codeLine.startsWith("(") && codeLine.endsWith(")")) {
                //去除两边括号，构建助记符的字符表
                codeLine = codeLine.substring(1, codeLine.length() - 1);
                MakeMap(codeLine, codeCount, 0, lineCount);
                continue;
            }
            //剩下的就是D指令，由于是第一次处理，所以说完全不需要管D指令
            codeCount++;
        }
        sc.close();





        //接下来是第二次的打开文件了,这一次，需要使用字符表来进行处理
        file = new File(args[0]);
        //创建一个新文件，往这个文件里写机器码
        new File("MyOutput.hack").createNewFile();
        File newFile = new File("MyOutput.hack");
        FileOutputStream fos = new FileOutputStream(newFile);
        sc = new Scanner(file);

        lineCount = 0;
        String getMachineCode;
        
        while (sc.hasNextLine()) {
            codeLine = sc.nextLine();
            codeLine = codeLine.split("//")[0];   //去除注释部分的代码
            lineCount++;

            codeLine = codeLine.strip();
            if (codeLine.length() == 0) continue;   //这是直接的，一行只有空格的情况
            if (codeLine.startsWith("//")) continue;    //这是注释的情况
            if (codeLine.startsWith("@")) {
                //去除@符号
                codeLine = codeLine.substring(1, codeLine.length());
                getMachineCode = GetAMachineCode(codeLine);
                printFile(getMachineCode, fos);
                continue;
            }
            if (codeLine.startsWith("(") && codeLine.endsWith(")")) {
                //助记符就不要瞎耽误工夫了
                // //去除两边括号，构建助记符的字符表
                // codeLine = codeLine.substring(1, codeLine.length() - 1);
                // getMachineCode = GetAMachineCode(codeLine);
                // printFile(getMachineCode, fos);
                continue;
            }
            //最后只剩下对D的处理了
            getMachineCode = GetDMachineCode(codeLine, lineCount);
            printFile(getMachineCode, fos);
        }

        sc.close();
        fos.close();

        // for (String k : map.keySet()) {
        //     if (k.contains("ponggame")) {
        //         System.out.println(k + ": " + map.get(k));
        //     }
        // }
    }


    public static void Init_() {
        //初始化符号表
        map = new HashMap<String, Integer>();
        VarNumber = 0;
        map.put("SP", 0);
        map.put("LCL", 1);
        map.put("ARG", 2);
        map.put("THIS", 3);
        map.put("THAT", 4);
        map.put("SCREEN", 16384);
        map.put("KBD", 24576);
        String temp;
        for (int i = 0; i <= 15; i++) {
            temp = "R" + String.valueOf(i);
            map.put(temp, i);
        }


        //对合适字符集进行初始化
        used = new HashSet<>();
        used.add('_');
        used.add('.');
        used.add(':');
        used.add('$');
        //添加字母大小写
        for (int i = 0; i < 26; i++) {
            used.add((char)('a' + i));
            used.add((char)('A' + i));
        }
        //添加数字
        for (int i = 0; i < 10; i++) {
            used.add((char)('0' + i));
        }


        //对DCodeUsed进行初始化
        DCodeUsed = new HashMap<String, String>();
        DCodeUsed.put("0", "0101010");
        DCodeUsed.put("1", "0111111");
        DCodeUsed.put("-1", "0111010");
        DCodeUsed.put("D", "0001100");
        DCodeUsed.put("A", "0110000");
        DCodeUsed.put("!D", "0001101");
        DCodeUsed.put("!A", "0110001");
        DCodeUsed.put("-D", "0001111");
        DCodeUsed.put("-A", "0110011");
        DCodeUsed.put("D+1", "0011111");
        DCodeUsed.put("A+1", "0110111");
        DCodeUsed.put("D-1", "0001110");
        DCodeUsed.put("A-1", "0110010");
        DCodeUsed.put("D+A", "0000010");
        DCodeUsed.put("D-A", "0010011");
        DCodeUsed.put("A-D", "0000111");
        DCodeUsed.put("D&A", "0000000");
        DCodeUsed.put("D|A", "0010101");
        DCodeUsed.put("M", "1110000");
        DCodeUsed.put("!M", "1110001");
        DCodeUsed.put("-M", "1110011");
        DCodeUsed.put("M+1", "1110111");
        DCodeUsed.put("M-1", "1110010");
        DCodeUsed.put("D+M", "1000010");
        DCodeUsed.put("D-M", "1010011");
        DCodeUsed.put("M-D", "1000111");
        DCodeUsed.put("D&M", "1000000");
        DCodeUsed.put("D|M", "1010101");



        DCodeDest = new HashMap<String, String>();
        DCodeDest.put("M", "001");
        DCodeDest.put("D", "010");
        DCodeDest.put("MD", "011");
        DCodeDest.put("A", "100");
        DCodeDest.put("AM", "101");
        DCodeDest.put("AD", "110");
        DCodeDest.put("AMD", "111");


        DCodeJump = new HashMap<String, String>();
        DCodeJump.put("JGT", "001");
        DCodeJump.put("JEQ", "010");
        DCodeJump.put("JGE", "011");
        DCodeJump.put("JLT", "100");
        DCodeJump.put("JNE", "101");
        DCodeJump.put("JLE", "110");
        DCodeJump.put("JMP", "111");
    }


    //构造字符表
    public static void MakeMap(String codeLine, int codeCount, int ifVar, int lineCount) throws Exception{
        //获取对应的字符数组，更便于处理
        char [] ch = codeLine.toCharArray();
        if (ch.length == 0) {
            System.err.println("源码有问题， 第" + lineCount + "行：空符号");
            throw new Exception();
        }
        if (ifVar == 0) {
            //这是助记符的符号表，要求都是字母且全部要大写
            //ch[i] < 65 && ch[i] > 90，本来这应该是那个if里的条件，但是想想还是算了
            //我就不要求大写，你能拿我咋办?
            for (int i = 0; i < ch.length; i++) {
                if (!used.contains(ch[i])) {
                    System.err.println("源码有问题，第" + lineCount + "行：不规范的助记符写法");
                    throw new Exception();
                }
            }
            //这里+1的逻辑需要得到注意,还有，如果提前这个助记符被误认为了是变量，我们需要调整
            //所以这里同时存在着创建和修改助记符
            map.put(codeLine, codeCount + 1);
        }
        //这个时候就是负责构建变量字符表的
        else {
            //判断它是不是静态变量:(我把这串代码加上去之后，输出结果和Pong.hack完全一样，没有一行有差别)
            if (codeLine.matches( "^[a-zA-Z]+\\.\\d+$")) {
                if (map.containsKey(codeLine)) {
                    return;
                }
                map.put(codeLine, 16 + staticVarNum++);
                return;   
            }
            //我突然发现其实还可以@256,@0这样操作，我C了真神人了
            else if (used.contains(ch[0]) && (ch[0] < '0' || ch[0] > '9')) {

                //这个时候需要创建一个简单的状态机
                int var = 1;
                while (var < ch.length) {
                    if (!used.contains(ch[var])) {
                        System.err.println("源码有问题，第" + lineCount + "行： 不规范的A指令写法");
                        throw new Exception();
                    }
                    var++;
                }
                //通过检查的字符串，还需要最后一道手续，才可以加入字符表
                if (map.containsKey(codeLine)) {
                    return;
                }
                else {
                    map.put(codeLine, 1024 + VarNumber);
                    VarNumber++;
                }
            }
            else {
                //如果是纯数字，那么也可以加入符号表里去，其数值和真实数值一样行了吧？
                int n = 0;
                for (int i = 0; i < ch.length; i++) {
                    if (ch[i] > '9' || ch[i] < '0') {
                        System.err.println("源码有问题，第" + lineCount + "行： 不规范的A指令写法");
                        throw new Exception();
                    }
                    n = n * 10 + ch[i] - '0';
                }
                map.put(codeLine, n);
            }
        }
    }

    public static void printFile(String str, FileOutputStream fos) throws IOException {
        str = str + "\n";
        fos.write(str.getBytes());
    }

    public static String GetAMachineCode(String code) {
        int n = map.get(code);
        String str = Integer.toBinaryString(n);
        while (str.length() < 15) {
            str = "0" + str;
        }
        str = "0" + str;
        return str;
    }

    public static String GetDMachineCode(String codeLine, int lineCount) throws Exception {

        String code = "111";
        String [] chars = codeLine.split("[=;]");
        String comp, dest, jump;
        
        //四种情况，分别是有没有“=“和有没有”;“引起的
        if (codeLine.contains("=")) {
            //有=号，且有分号
            if (codeLine.contains(";")) {
                comp = DCodeUsed.get(chars[1]);
                dest = DCodeDest.get(chars[0]);
                jump = DCodeJump.get(chars[2]);
                if (comp == null || dest == null || jump == null) {
                    System.err.println("源码有问题，第" + lineCount + "行： 不规范的D指令写法");
                    throw new Exception();
                }
                code += code + comp + dest + jump;
            }
            //有等于号，但是没分号
            else {
                comp = DCodeUsed.get(chars[1]);
                dest = DCodeDest.get(chars[0]);
                if (comp == null || dest == null) {
                    System.err.println("源码有问题，第" + lineCount + "行： 不规范的D指令写法");
                    throw new Exception();
                }
                code = code + comp + dest + "000";
            }
        }
        else {
            if (codeLine.contains(";")) {
                //没有等于号，有分号
                comp = DCodeUsed.get(chars[0]);
                jump = DCodeJump.get(chars[1]);
                if (comp == null || jump == null) {
                    System.err.println("源码有问题，第" + lineCount + "行： 不规范的D指令写法");
                    throw new Exception();
                }
                code = code + comp + "000" + jump;
            }
            else {
                //分号和等于号都没得
                System.err.println("源码有问题，第" + lineCount + "行： 不规范的D指令写法");
                    throw new Exception();
            }
        }
        return code;
    }
}
