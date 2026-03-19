import java.io.*;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Scanner;


//对这整个体系的想法是：
/*
*首先，读取.vm文件，一行行解析文件里的指令
*然后判断指令的类别，使用四种不同的函数来分别处理四种不同的指令
*如果需要一些全局数据结构，可以static定义一些全局变量来存储这些数据结构
*为了满足可扩展性质，关键是函数扩展
 */
public class VMAssember {
    //分类四种指令类型
    static HashMap<String, Integer> instructionType;
    //内存段区域对应的寄存器
    static HashMap<String, String> segment_to_register; 
    static HashMap<String, String> StackArithimType;

    //这个变量的意义有点曲折，因为如果想在代码里实现lt，eq这些命令，子程序是必须要有跳转的
    //而跳转的变量的名字不能一样，所以靠这个来让每次调用lt，eq这些指令时，生成的子汇编命令集里需要有不同的跳转
    //从而达到这个效果，目前想不到更好的解决方案了
    static int TempJumpNum = 0;

    //这个是一样的，每次函数调用的那个返回地址，都需要这个东西来区分
    static int return_address_num = 0;
    static int TempVarNum = 0;   //临时变量，是return函数里用到的


    //为什么会有这个path，我需要阐述的是，我们真正的vm编译器，是针对整个文件夹里面的全部的.vm文件来说的
    //所以我的初步想法是，修改我的代码，使用另外一个引导类来调用我的这个类的main函数（这是完全可行的）
    //而这个文件的路径就会以String [] args的形式被传递进来
    //所以有了这个path来选择文件
    static String filename;


    static int line;

    public static void init_(){
        //首先是对vm命令的指令类型分类
        //堆栈算术指令
        instructionType = new HashMap<String, Integer>();
        instructionType.put("add", 1);
        instructionType.put("sub", 1);
        instructionType.put("neg", 1);
        instructionType.put("eq", 1);
        instructionType.put("gt", 1);
        instructionType.put("lt", 1);
        instructionType.put("and", 1);
        instructionType.put("or", 1);
        instructionType.put("not", 1);
        //内存访问指令
        instructionType.put("pop", 2);
        instructionType.put("push", 2);

        //程序控制指令
        instructionType.put("label", 3);
        instructionType.put("goto", 3);
        instructionType.put("if-goto", 3);

        //函数控制指令
        instructionType.put("function", 4);
        instructionType.put("call", 4);
        instructionType.put("return", 4);



        //然后是对内存块到寄存器对应的初始化
        segment_to_register = new HashMap<String, String>();
        segment_to_register.put("local", "LCL");
        segment_to_register.put("argument", "ARG");
        segment_to_register.put("this", "THIS");
        segment_to_register.put("that", "THAT");
        //由于temp是直接的内存寻址，就给5就行,其余也是一样
        segment_to_register.put("temp", "5");
        segment_to_register.put("pointer", "3");
        segment_to_register.put("static", "16");
        //constant是立即数寻址，所以特殊对待就好了
        segment_to_register.put("constant",  "constant");

        //对栈算术运算，需要一些方式才能获得最终结果
        StackArithimType = new HashMap<String, String>();
        StackArithimType.put("add", "+");
        StackArithimType.put("sub", "-");
        StackArithimType.put("and", "&");
        StackArithimType.put("or", "|");
        StackArithimType.put("neg", "-");
        StackArithimType.put("not", "!");
        StackArithimType.put("eq", "JEQ");
        StackArithimType.put("gt", "JGT");
        StackArithimType.put("lt", "JLT");
    }  


    public static String [] ParserInstruction(String code) {
        //对code逐字符遍历，只可能遍历到空字符串或者不是空字符串
        //弄一个状态机，三个状态：当前是建设字符串还是去除空串？分别是0和1
        //-1表示初始状态
        char [] ch = code.toCharArray();
        ArrayList<String> arr = new ArrayList<String>();
        int state_ = -1;
        String str = "";
        for (int i = 0; i < ch.length; i++) {
            //如果当前状态是初始状态
            if (state_ == -1) {
                if (ch[i] == ' ') {
                    state_ = 0;
                }
                else {
                    str += Character.toString(ch[i]);
                    state_ = 1;
                }
            }
            //如果当前状态是建设字符串的状态
            else if (state_ == 1) {
                //出现空字符串，这个字符串建设完毕
                if (ch[i] == ' ') {
                    arr.add(str);
                    str = "";
                    state_ = 0;
                }
                else {
                    str += Character.toString(ch[i]);
                    state_ = 1;
                }
            }
            //如果当前状态是去除空字符串的状态
            else {
                if (ch[i] == ' ') {
                    state_ = 0;
                }
                else {
                    str = Character.toString(ch[i]);
                    state_ = 1;
                }

            }

        }
        //最后一步预防一下，如果str有实体字符串但是循环结束了，那么还要把str加进去
        if (!str.equals("")) {
            arr.add(str);
        }
        return arr.toArray(new String[arr.size()]);
    }

    //程序真正的入口点，第一个参数是此时要被翻译的文件名字
    public static void ProgramEntry(String[] args) throws Exception {
        //去掉.vm
        filename = args[0].substring(0, args[0].length() - 3);

        File file = new File(args[1] + "/" + args[0]);

        if (!file.exists()) {
            System.err.println("文件打开失败");
            throw new Exception();
        }

        //第二个参数和第三个参数组合得到输出文件的文件名字
        File outputFile = new File(args[1] + "/" + args[2]);
        FileOutputStream fos = new FileOutputStream(outputFile, true);

        Scanner sc = new Scanner(file);
        //对这些关键数据结构进行初始化


        //将line升格为全局静态变量，这样异常捕获时能知道是哪里出错了
        line = 0; //记录原文的行数，以便输出报错能确定是原文的哪一行
        String code;
        String [] instruction;   //
        String [] outputInstruction;   //被写入目标文件里的字符串序列
        //逐行遍历原文的长度

        if (filename.equals("Sys")) {
            System.out.println("到达Sys，这是一个调试点位");
        }

        while (sc.hasNextLine()) {
            line++;
            code = sc.nextLine();
            //去掉两边的空格，回车制表等符号
            code = code.strip();
            if (code.length() == 0) continue;   //把纯一个空格占一行的字符串吃掉
            //先把纯注释给吃掉
            if (code.startsWith("//")) continue;
            code = code.split("[//]")[0];  //去掉该行后面的注释
            code = code.strip();
            //用这个函数来解析字符串
            instruction = ParserInstruction(code);

            //接下来是对这个指令的具体解析,分类讨论，并将其输出
            if (instructionType.get(instruction[0]) == 1) {   //如果是堆栈指针命令的话
                outputInstruction =  StackArithimetic(instruction, line);
                print_(outputInstruction, fos);   
            }
            else if (instructionType.get(instruction[0]) == 2) {   //如果是堆栈指针命令的话
                outputInstruction =  MemoryAccess(instruction, line);
                print_(outputInstruction, fos);   
            }
            else if (instructionType.get(instruction[0]) == 3) {   //如果是堆栈指针命令的话
                outputInstruction =  ProgramControl(instruction, line);
                print_(outputInstruction, fos);   
            }
            else if (instructionType.get(instruction[0]) == 4) {   //如果是堆栈指针命令的话
                outputInstruction =  FunctionControl(instruction, line);
                print_(outputInstruction, fos);   
            }
            else {
                System.err.println("第" + line + "行：不规范的vm指令");
                throw new Exception();
            }
        }

        sc.close();
        fos.close();
    }

    //打印内容到目标文件里去
    public static void print_(String [] args, FileOutputStream fos) throws IOException {
        String s = "";
        for (int i = 0; i < args.length; i++) {
            s += args[i] + "\n";
        }
        fos.write(s.getBytes());
    }



    public static String [] StackArithimetic(String [] instruction, int line) throws Exception {
        //拢共就一个命令的命令类型，有参数一定错了哈
        if (instruction.length > 1) {
            System.err.println("第" + line + "行：不规范的vm指令");
            throw new Exception();
        }
        ArrayList<String> arr = new ArrayList<String>();
        //此时，instruction一定是下面几种之一，不是就报错哈,下面的写法还便于检查，很方便喽
        //写这些对应代码时，不要假设寄存器A和D里面事先存储了任何有意义的值
        if (instruction[0].equals("add") || 
            instruction[0].equals("sub") ||
            instruction[0].equals("and") ||
            instruction[0].equals("or")) {
            arr.add("@SP");
            arr.add("M=M-1");
            arr.add("A=M");
            arr.add("A=A-1");
            arr.add("D=M");
            arr.add("@SP");
            arr.add("A=M");
            arr.add("D=D" + StackArithimType.get(instruction[0]) + "M");
            arr.add("A=A-1");
            arr.add("M=D");
        }
        else if (instruction[0].equals("neg") ||
                 instruction[0].equals("not")) {
                arr.add("@SP");
                arr.add("A=M");
                arr.add("A=A-1");
                arr.add("M=" + StackArithimType.get(instruction[0]) + "M");
        }
        else if (instruction[0].equals("eq") ||
                 instruction[0].equals("gt") ||
                 instruction[0].equals("lt")) {
                arr.add("@SP");
                arr.add("M=M-1");
                arr.add("A=M");
                arr.add("A=A-1");
                arr.add("D=M");
                arr.add("@SP");
                arr.add("A=M");
                arr.add("D=D-M");
                arr.add("@True_smallJump_" + TempJumpNum);
                arr.add("D;" + StackArithimType.get(instruction[0]));
                arr.add("@SP");
                arr.add("A=M");
                arr.add("A=A-1");
                arr.add("M=0");
                arr.add("@False_smallJump_" + TempJumpNum);
                arr.add("0;JMP");
                arr.add("(True_smallJump_" + TempJumpNum + ")");
                arr.add("@SP");
                arr.add("A=M");
                arr.add("A=A-1");
                arr.add("M=-1");
                arr.add("(False_smallJump_" + TempJumpNum + ")");
                TempJumpNum++;
        }
        else {
            System.err.println("第" + line + "行：不规范的vm指令");
            throw new Exception();
        }
        return arr.toArray(new String[arr.size()]);
    }

    //得到的asm文件，通过了全部的测试样例！！没改几遍就拿下了。
    public static String [] MemoryAccess(String [] instruction, int line) throws Exception {
        if (instruction.length != 3 || !instruction[2].matches("\\d+")) {
            System.err.println("第" + line + "行：不规范的vm指令");
            throw new Exception();
        }
        ArrayList<String> arr = new ArrayList<String>();
        //是入栈的命令
        if (instruction[0].equals("push")) {
            //判断是不是temp，static，pointer这样的段哈，他们的键对应的值都是数
            if (segment_to_register.get(instruction[1]).matches("\\d+")) {
                //如果是static，需要额外处理
                //这里怎么说呢？其实本来我的代码是要处理很多的.vm文件的，所以每一个.vm文件指向的那个
                //static i都不一样，这就引出了危机。
                String str = "";
                if (instruction[1].equals("static")) {
                    str += filename;
                    str += "." + instruction[2];
                }
                else {
                    int n = Integer.parseInt(segment_to_register.get(instruction[1]));
                    n += Integer.parseInt(instruction[2]);
                    str = String.valueOf(n);
                }
                arr.add("@" + str);
                arr.add("D=M");
                arr.add("@SP");
                arr.add("A=M");
                arr.add("M=D");
                arr.add("@SP");
                arr.add("M=M+1");
            }
            //判断是不是constant
            else if (segment_to_register.get(instruction[1]).equals("constant")) {
                arr.add("@" + instruction[2]);
                arr.add("D=A");
                arr.add("@SP");
                arr.add("A=M");
                arr.add("M=D");
                arr.add("@SP");
                arr.add("M=M+1");
            }
            //判断是不是剩下四个:local,argument,this,that
            else if (segment_to_register.containsKey(instruction[1])) {
                arr.add("@" + segment_to_register.get(instruction[1]));
                arr.add("D=M");
                arr.add("@" + instruction[2]);
                arr.add("A=D+A");
                arr.add("D=M");
                arr.add("@SP");
                arr.add("A=M");
                arr.add("M=D");
                arr.add("@SP");
                arr.add("M=M+1");
            }
            else {
                System.err.println("第" + line + "行：不规范的vm指令");
                throw new Exception();
            }
        }
        //是出栈的指令
        else if (instruction[0].equals("pop")) {
            //判断是不是temp，static，pointer这样的段哈，他们的键对应的值都是数
            if (segment_to_register.get(instruction[1]).matches("\\d+")) {
                //如果是static，需要额外处理
                //这里怎么说呢？其实本来我的代码是要处理很多的.vm文件的，所以每一个.vm文件指向的那个
                //static i都不一样，这就引出了危机。
                String str = "";
                if (instruction[1].equals("static")) {
                    str += filename;
                    str += "." + instruction[2];
                }
                else {
                    int n = Integer.parseInt(segment_to_register.get(instruction[1]));
                    n += Integer.parseInt(instruction[2]);
                    str = String.valueOf(n);
                }
                arr.add("@SP");
                arr.add("M=M-1");
                arr.add("A=M");
                arr.add("D=M");
                arr.add("@" + str);
                arr.add("M=D");
            }
            //判断是不是constant
            else if (segment_to_register.get(instruction[1]).equals("constant")) {
                //pop constant i:这是一个完全无意义的行为，constant是一个伪段
                System.err.println("第" + line + "行：不规范的vm指令");
                throw new Exception();
            }
            //判断是不是剩下四个:local,argument,this,that
            else if (segment_to_register.containsKey(instruction[1])) {
                arr.add("@" + segment_to_register.get(instruction[1]));
                arr.add("D=M");
                arr.add("@" + instruction[2]);
                arr.add("D=D+A");
                arr.add("@13");  //临时使用一下temp段来存储中间结果
                arr.add("M=D");
                arr.add("@SP");
                arr.add("M=M-1");
                arr.add("A=M");
                arr.add("D=M");
                arr.add("@13");
                arr.add("A=M");
                arr.add("M=D");
            }
            else {
                System.err.println("第" + line + "行：不规范的vm指令");
                throw new Exception();
            }
        }
        //这一步其实有点多此一举了
        else {
            System.err.println("第" + line + "行：不规范的vm指令");
            throw new Exception();
        }

        return arr.toArray(new String[arr.size()]);
    }

    public static String [] ProgramControl(String [] instruction, int line) throws Exception {
        if (instruction.length != 2) {
            System.err.println("第" + line + "行：不规范的vm指令");
            throw new Exception();
        }
        ArrayList<String> arr = new ArrayList<String>();
        //设置标签，巨简单
        char [] chars = instruction[1].toCharArray();

        //判断这个标签格式是否合法
        for (int i = 0; i < chars.length; i++) {
            if (i == 0) {
                if ((chars[i] >= 'a' && chars[i] <= 'z') ||
                    (chars[i] >= 'A' && chars[i] <= 'Z') || 
                    chars[i] == '_' || chars[i] == '.' || chars[i] == ':') {
                        continue;
                    }
                else {
                    System.err.println("第" + line + "行：不规范的vm指令");
                    throw new Exception();
                }
            }
            else if ((chars[i] >= '0' && chars[i] <= '9') ||
                    (chars[i] >= 'a' && chars[i] <= 'z') ||
                    (chars[i] >= 'A' && chars[i] <= 'Z') || 
                    chars[i] == '_' || chars[i] == '.' || chars[i] == ':') {
                        continue;
                }
                else {
                    System.err.println("第" + line + "行：不规范的vm指令");
                    throw new Exception();
                }
        }

        if (instruction[0].equals("label")) {
            String str = "(" + filename + "$" + instruction[1] + ")";
            arr.add(str);
        }
        //goto也巨简单
        else if (instruction[0].equals("goto")) {
            String str = filename + "$" + instruction[1];
            arr.add("@" + str);
            arr.add("0;JMP");
        }
        else if (instruction[0].equals("if-goto")) {
            String str = filename + "$" + instruction[1];
            arr.add("@SP");
            arr.add("M=M-1");
            arr.add("A=M");
            arr.add("D=M");
            arr.add("@" + str);
            arr.add("D;JNE");
        }
        else {
            System.err.println("第" + line + "行：不规范的vm指令");
            throw new Exception();
        }
        return arr.toArray(new String[arr.size()]);
    }




    //这个应该是最难的部分了
    public static String [] FunctionControl(String [] instruction, int line) throws Exception{
        ArrayList<String> arr = new ArrayList<String>();
        if (instruction[0].equals("function") && instruction.length == 3) {
            //循环次数
            int n = Integer.parseInt(instruction[2]);
            arr.add("(" + instruction[1] + ")");
            for (int i = 0; i < n; i++) {
                arr.add("@SP");
                arr.add("A=M");
                arr.add("M=0");
                arr.add("@SP");
                arr.add("M=M+1");
            }
        }
        else if (instruction[0].equals("call") && instruction.length == 3) {
            //该函数的n个参数(n个参数被压入之后才会再开始运行)
            //一个默认假设/要求是，当程序运行到这里时，这n个参数已经被压入进去了
            int n = Integer.parseInt(instruction[2]);
            arr.add("@return_address_" + return_address_num);
            arr.add("D=A");
            arr.add("@SP");
            arr.add("A=M");
            arr.add("M=D");  
            arr.add("@SP");
            arr.add("M=M+1");  //这一部分对应push return_address

            arr.add("@LCL");
            arr.add("D=M");
            arr.add("@SP");
            arr.add("A=M");
            arr.add("M=D");
            arr.add("@SP");
            arr.add("M=M+1");  //这一部分对应push LCL

            arr.add("@ARG");
            arr.add("D=M");
            arr.add("@SP");
            arr.add("A=M");
            arr.add("M=D");
            arr.add("@SP");
            arr.add("M=M+1");  //这一部分对应push ARG

            arr.add("@THIS");
            arr.add("D=M");
            arr.add("@SP");
            arr.add("A=M");
            arr.add("M=D");
            arr.add("@SP");
            arr.add("M=M+1");  //这一部分对应push THIS

            arr.add("@THAT");
            arr.add("D=M");
            arr.add("@SP");
            arr.add("A=M");
            arr.add("M=D");
            arr.add("@SP");
            arr.add("M=M+1");  //这一部分对应push THAT

            arr.add("@SP");
            arr.add("D=M");
            arr.add("@" + Integer.toString(n + 5));
            arr.add("D=D-A");
            arr.add("@ARG");
            arr.add("M=D");  //这一部分对应ARG=SP-n-5

            arr.add("@SP");
            arr.add("D=M");
            arr.add("@LCL");
            arr.add("M=D");  //这一部分对应LCL=SP

            arr.add("@" + instruction[1]);
            arr.add("0;JMP");   //这一部分对应goto f

            //这一部分对应（return address）
            arr.add("(return_address_" + return_address_num + ")"); 
            //使用完之后不能忘记自增+1
            return_address_num++;
        }
        else if (instruction[0].equals("return") && instruction.length == 1) {
            //这次是return，返回函数，退出栈帧，且把原先的函数调用取回来
            arr.add("@LCL");
            arr.add("D=M");
            arr.add("@TempVar_" + TempVarNum);  //生成临时变量存储数据
            arr.add("M=D");   //这一部分对应FRAME=LCL（临时变量）
            
            arr.add("@TempVar_" + TempVarNum);
            arr.add("D=M");
            arr.add("@5");
            arr.add("A=D-A");
            arr.add("D=M"); //D得到了FRAME-5所指向的地址里的数据，也就是返回地址RET
            arr.add("@13");
            arr.add("M=D");   //把这个RET暂时存储在R13里,这一部分对应RET=*(FRAME-5)

            arr.add("@SP");
            arr.add("M=M-1");
            arr.add("A=M");
            arr.add("D=M");
            arr.add("@ARG");
            arr.add("A=M");
            arr.add("M=D");   //这一部分对应*ARG=pop()，其实就是函数的返回值嘛

            arr.add("@ARG");
            arr.add("D=M");
            arr.add("D=D+1");
            arr.add("@SP");
            arr.add("M=D");  //这一部分对应SP=ARG+1，也就是这一步直接退出了全部栈帧，后面就是恢复原来函数的那些段指针了

            arr.add("@TempVar_" + TempVarNum);
            arr.add("D=M");
            arr.add("@1");
            arr.add("A=D-A");
            arr.add("D=M");
            arr.add("@THAT");
            arr.add("M=D");   //这一部分是对应THAT = *(FRAME-1)

            arr.add("@TempVar_" + TempVarNum);
            arr.add("D=M");
            arr.add("@2");
            arr.add("A=D-A");
            arr.add("D=M");
            arr.add("@THIS");
            arr.add("M=D");   //这一部分是对应THIS = *(FRAME-2)

            arr.add("@TempVar_" + TempVarNum);
            arr.add("D=M");
            arr.add("@3");
            arr.add("A=D-A");
            arr.add("D=M");
            arr.add("@ARG");
            arr.add("M=D");   //这一部分是对应ARG = *(FRAME-3)

            arr.add("@TempVar_" + TempVarNum);
            arr.add("D=M");
            arr.add("@4");
            arr.add("A=D-A");
            arr.add("D=M");
            arr.add("@LCL");
            arr.add("M=D");   //这一部分是对应LCL = *(FRAME-4)

            arr.add("@13");//RET的值存储在RAM[13]里
            arr.add("A=M");
            arr.add("0;JMP");  //这一部分是对应goto RET
            TempVarNum++;
        }
        else {
            System.err.println("第" + line + "行：不规范的vm指令");
            throw new Exception();
        }
        return arr.toArray(new String[arr.size()]);
    }


    public static void main(String [] args) throws Exception{
        //先初始化程序
        init_();
        String folderRelativePath = "ProgramFlow/BasicLoop";
        File targetFolder = new File(folderRelativePath);
        //确保文件存在
         if (!targetFolder.exists()) {
            System.err.println("错误：指定的文件夹不存在 → " + folderRelativePath);
            return;
        }
        //确保这个targetFolder文件是文件夹
        if (!targetFolder.isDirectory()) {
            System.err.println("错误：指定路径不是文件夹 → " + folderRelativePath);
            return;
        }
        //列出了该文件夹下面的全部子文件
        File[] files = targetFolder.listFiles();
        if (files == null) {
            System.err.println("错误：无法读取文件夹内容（可能权限不足）→ " + folderRelativePath);
            return;
        }

        //创建输出文件
        new File(folderRelativePath + "/" + "Output.asm").createNewFile();
        File outputFile = new File(folderRelativePath + "/" + "Output.asm");
        FileOutputStream fos = new FileOutputStream(outputFile, true);
        String BootProgram = "";
        BootProgram += "@256\n";
        BootProgram += "D=A\n";
        BootProgram += "@SP\n";
        BootProgram += "M=D\n";  //SP设置为256

        // 2. 手动展开 call Sys.init 0 的逻辑
        // 2.1 Push return address
        BootProgram += "@Bootstrap$ret\n";
        BootProgram += "D=A\n";
        BootProgram += "@SP\n";
        BootProgram += "A=M\n";
        BootProgram += "M=D\n";
        BootProgram += "@SP\n";
        BootProgram += "M=M+1\n";
        // 2.2 Push LCL
        BootProgram += "@LCL\n";
        BootProgram += "D=M\n";
        BootProgram += "@SP\n";
        BootProgram += "A=M\n";
        BootProgram += "M=D\n";
        BootProgram += "@SP\n";
        BootProgram += "M=M+1\n";
        // 2.3 Push ARG
        BootProgram += "@ARG\n";
        BootProgram += "D=M\n";
        BootProgram += "@SP\n";
        BootProgram += "A=M\n";
        BootProgram += "M=D\n";
        BootProgram += "@SP\n";
        BootProgram += "M=M+1\n";
        // 2.4 Push THIS
        BootProgram += "@THIS\n";
        BootProgram += "D=M\n";
        BootProgram += "@SP\n";
        BootProgram += "A=M\n";
        BootProgram += "M=D\n";
        BootProgram += "@SP\n";
        BootProgram += "M=M+1\n";
        // 2.5 Push THAT
        BootProgram += "@THAT\n";
        BootProgram += "D=M\n";
        BootProgram += "@SP\n";
        BootProgram += "A=M\n";
        BootProgram += "M=D\n";
        BootProgram += "@SP\n";
        BootProgram += "M=M+1\n";
        // 2.6 ARG = SP - 0 - 5 (nArgs=0)
        BootProgram += "@SP\n";
        BootProgram += "D=M\n";
        BootProgram += "@5\n";
        BootProgram += "D=D-A\n";
        BootProgram += "@ARG\n";
        BootProgram += "M=D\n";
        // 2.7 LCL = SP
        BootProgram += "@SP\n";
        BootProgram += "D=M\n";
        BootProgram += "@LCL\n";
        BootProgram += "M=D\n";
        // 2.8 goto Sys.init,从这里进入Sys.init
        BootProgram += "@Sys.init\n";
        BootProgram += "0;JMP\n";
        // 2.9 (return address)
        BootProgram += "(Bootstrap$ret)\n";
        fos.write(BootProgram.getBytes());
        fos.close();

        //异常捕获，方便定位错误地点
        try{
            for (File file : files) {
                // 仅处理「文件」且「后缀是.vm」的对象（排除目录）
                if (file.isFile() && file.getName().toLowerCase().endsWith(".vm")) {
                    //对每一份.vm文件都执行一遍ProgramEntry，全部都写入Output.asm里面去
                    ProgramEntry(new String[]{file.getName(), folderRelativePath, "Output.asm"}); 
                }
            }
        }
        catch (Exception e) {
            System.out.println("文件为: " + filename + " 行数为： " + line);
            e.printStackTrace();
            return;
        }
        
    }
}