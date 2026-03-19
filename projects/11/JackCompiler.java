import java.io.File;
import java.io.FileInputStream;
import java.io.FileWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;

//不是，真尴尬啊，“解析”的英文单词是Parser，我的语法分析里的函数都是Praser，我无语了 


public class JackCompiler {

     public static void main(String[] args) throws Exception {
        // 1. 你的语法分析器生成 AST
        JackParser parser = new JackParser("input/", "Main");
        
        // 2. 我的编译引擎生成 VM 代码
        CompilationEngine engine = new CompilationEngine(parser.root, "output/Main.vm");
        //启动编译的函数
        engine.compileClass();
        
        System.out.println("编译完成！生成了 Main.vm");
    }

}


//给一个要求：单行注释不能和多行注释混用
class JackTokenizer {
    //每一个具体的token节点
    public static class token_node{
        public String token_type;  //token的种类,一共五种：标识符，关键字，符号，整数常量以及字符串常量
        public String token_value; //token的值
        public int token_line;  //token所处的行,便于输出最终报错
        public int token_column; //token所处的列，便于输出最终报错

        public token_node(String type, String val, int line, int column) {
            token_type = type;
            token_value = val;
            token_line = line;
            token_column = column;
        }
        public token_node() {

        }
    }

    static HashSet<String> KEYWORDS;  //keyword关键字的类型集合
    static HashSet<String> SYMBOLS;  //symbol特殊符号集合
    //非常关键的token序列来了
    static ArrayList<token_node> token_sequence;
    //用于遍历token_sequence这个token序列的“迭代器”(也就是下标哈)
    static int token_index_point;
    static char [] raw_char_sequence;   //从.jack文件里提取的初始字符序列，用于构建生成token序列 

    //初始化这些相关信息
    public static void init_(String input_path, String filename) throws Exception{
        //对关键字初始化
        String [] keywords = {
        "class", "constructor", "function", "method", "field", "static", "var",
        "int", "char", "boolean", "void", "true", "false", "null", "this",
        "let", "do", "if", "else", "while", "return"
        };
        KEYWORDS = new HashSet<String>();
        for (String s : keywords) {
            KEYWORDS.add(s);
        }

        //特殊符号初始化
        String [] symbols = {"{", "}", "(", ")", "[", "]", ".", ",", ";", "+", "-", "*", "/",
               "&", "|", "<", ">", "=", "~"};
        SYMBOLS = new HashSet<String>();
        for (String s: symbols) {
            SYMBOLS.add(s);
        }
        
        //字符序列的初始化
        token_sequence = new ArrayList<token_node>();

        //迭代字符序列的代码的初始化
        token_index_point = 0;


        File file = new File(input_path + filename + ".jack");
        FileInputStream fis = new FileInputStream(file);
        if (fis == null) {
            System.err.println("文件打不开");
            throw new Exception();
        }
        //文件别太大了，不然不好搞
        long fileLength = file.length();
        
        byte [] bytes = new byte[(int) fileLength + 1];

        //将文件里的内容，以字符串的形式尽数读入bytes里去,再转化为char数组
        fis.read(bytes);
        String content = new String(bytes, StandardCharsets.UTF_8) + " ";//为原始文件的最后一行私自加上一个空格，
        // 这是为了使用状态机读取字符序列，最终让状态回正.得到初始字符序列
        raw_char_sequence = content.toCharArray();
        fis.close();
    }

    //输入为字符序列，输出为我们想要的字符序列
    public static void get_token_sequence() throws Exception {
        //设置空白字符
        HashSet<Character> blank_char = new HashSet<Character>();
        blank_char.add(' ');
        blank_char.add('\n');
        blank_char.add('\t');
        blank_char.add('\r');
        //使用状态机来获得字符序列的内容
        int current_line = 1;
        int current_column = 0;

        //设置三个状态：
        //第1个状态：0，即处于非注释状态中，完全的一般状态(到时候进入子状态机来完成字符串的构建)
        //第2个状态：-1，即处于单行注释状态中
        //第3个状态：-2，即处于多行注释状态中
        int current_state = 0;

        //巧妙利用浅拷贝的操作间接对其进行处理 
        char [] ch = raw_char_sequence;

        
        //主体循环,顺便一提，最后一个字符一定是一个空格字符，这是我为了方便自己设置的
        int i = 0;
        while (i < ch.length) {
            //更新此时字符所在的行与列,这是独立的行为,可以拆开来操作
            if (ch[i] == '\n') {
                current_column = 0;
                current_line++;
            }
            else current_column++;
            //我们偶尔也会有一个内循环（子状态机），在内循环里也不要忘记更新这两个数值

            //如果当前处于单行注释的情况下
            if (current_state == -1) {
                if (ch[i] == '\n') { 
                    current_state = 0;  //回到一般状态
                }
            }
            //如果当前处于多行注释的情况下
            else if (current_state == -2) {
                //到文件末尾了，这个时候是不可能有注释结尾了,直接报错
                if (i + 1 == ch.length) {
                    System.err.println("第" + current_line + "行，第" + current_column + "列：注释不规范");
                    throw new Exception();
                }
                //注释结束
                if (ch[i] == '*' && ch[i + 1] == '/') {
                    i++;   //本来这个i+1是下一次循环的下标了，但是我们提前预判了ch[i+1]所以可以跳过了
                    current_column++;   //但是在此之前先让记录column的这个自增哈
                    current_state = 0;  //恢复为一般状态
                }
            }
            //到达一般状态了
            else if (current_state == 0) {
                //没有到达文件末尾的字符 (我为文件末尾加上了一个space空格' '，所以到达末尾了就不用考虑后面的事情了)
                if (i + 1 < ch.length) {
                    //到达单行注释里了
                    if (ch[i] == '/' && ch[i + 1] == '/') {
                        i += 2; //和上面一样的解释，跳过一次循环
                        current_column += 2;
                        current_state = -1;
                        continue;
                    }
                    else if (ch[i] == '/' && ch[i + 1] == '*') {
                        i += 2;   //跳过一次循环
                        current_column += 2;
                        current_state = -2;
                        continue;
                    }
                }

                // 不会处于文件末尾的状态了， 接下来是要考虑那5种情况了
                // 空白字符直接跳过
                if (blank_char.contains(ch[i])) {
                    current_state = 0; // 不是很有必要的代码，只是强调一下依然会进入0状态
                }

                // 1.遇到数字了，进入了判断是否为数字常数的子状态机，假设000123是合法的写法，最后值为123
                else if (ch[i] >= '0' && ch[i] <= '9') {
                    token_node current_token = new token_node("IntegerConstant",
                            "", current_line, current_column);
                    // 进入了子状态机
                    while (!blank_char.contains(ch[i]) && !SYMBOLS.contains(String.valueOf(ch[i]))) {
                        // 如果突然冒出来一个非数字字符，且不是空白字符，那一定错了
                        if (ch[i] < '0' || ch[i] > '9') {
                            System.err.println("第" + current_line + "行，第" + current_column + "列：这是数字常量么？");
                            System.out.println(String.valueOf(ch[i - 1]) + String.valueOf(ch[i]) + String.valueOf(ch[i + 1]));  //断点调试
                            throw new Exception();
                        } else {
                            current_token.token_value += String.valueOf(ch[i]);
                        }
                        i++;
                        current_column++;
                    }
                    //状态机遍历到这个有意义的子token值的后面去了，所以需要current_line--以及i--
                    current_line--;
                    i--;
                    

                    //目前值的结果可能是类似“000123”这样的，要将其变成“123”, 去掉前面的000（不能理解为8进制哈）
                    for (int j = 0; j < current_token.token_value.length(); j++) {
                        if (current_token.token_value.charAt(j) != '0') {
                            current_token.token_value = current_token.token_value.substring(j, 
                                current_token.token_value.length());
                            break;
                        }
                    }
                    // 将结果置入原本的token序列里去
                    token_sequence.add(current_token);
                }

                //2. 遇到字符串了，进入了判断是否是字符串的状态机里
                else if (ch[i] == '\"') {
                    token_node current_token = new token_node("StringConstant",
                            "", current_line, current_column);
                    i++;
                    current_column++;
                    // 进入子状态机，遇不到\"直接框框吃字符
                    while (i < ch.length && ch[i] != '\"') {
                        current_token.token_value += String.valueOf(ch[i]);
                        i++;
                        current_column++;
                    }
                    // 字符串没有结尾，直接报错
                    if (i == ch.length) {
                        System.err.println("第" + current_line + "行，第" + current_column + "列：这个字符串没有结尾");
                        System.out.println(String.valueOf(ch[i - 1]) + String.valueOf(ch[i]) + String.valueOf(ch[i + 1]));  //断点调试
                        throw new Exception();
                    }
                    //将结果置入原本的token序列里面去
                    token_sequence.add(current_token);
                }
                
                //3.遇到symbol了
                else if (SYMBOLS.contains(String.valueOf(ch[i]))) {
                    token_node current_token = new token_node("symbol",
                            String.valueOf(ch[i]), current_line, current_column);
                    token_sequence.add(current_token);
                }
                //4.遇到标识符或者是关键字了(两种情况放置在一起讲)
                else if (Character.isLetter(ch[i]) || ch[i] == '_') {
                    token_node current_token = new token_node("",
                            "", current_line, current_column);
                    while (!blank_char.contains(ch[i]) && !SYMBOLS.contains(String.valueOf(ch[i]))) {
                        //标识符书写错误，直接报错
                        if (!(Character.isLetterOrDigit(ch[i]) || ch[i] == '_')) {
                            System.err.println("第" + current_line + "行，第" + current_column + "列：标识符书写错误");
                            throw new Exception();
                        }
                        current_token.token_value += String.valueOf(ch[i]);
                        i++;
                        current_column++;
                    }

                    //这个意义，是比较需要认真思考一下子的
                    i--;   
                    current_column--;

                    //这个时候标识符创建成功，判断它是不是保留的关键字
                    if (KEYWORDS.contains(current_token.token_value)) {
                        current_token.token_type = "keyword";
                    }
                    else {
                        current_token.token_type = "identifier";
                    }
                    //System.out.println(String.valueOf(ch[i]));
                    token_sequence.add(current_token);
                } else {
                    System.err.println("第" + current_line + "行，第" + current_column + "列: 未知的符号");        
                    throw new Exception();
                }
            }
            i++;
        }
    }

    public static boolean if_has_more_tokens() {
        return token_index_point < token_sequence.size();
    }

    public static void advance_token_index_point() {
        token_index_point++;
    }

    public static token_node get_current_token() {
        if (if_has_more_tokens()) {
            return token_sequence.get(token_index_point);
        }
        else {
            return null;
        }
    }

    //如果if_has_more_tokens()返回false，但是我们又需要输出报错位置的行和列
    //就可以使用这一招
    public static token_node get_last_token() {
        return token_sequence.get(token_sequence.size() - 1);
    }

    //靠着输入文件的地址来初始化得到字符序列
    public JackTokenizer(String input_path, String filename) throws Exception {
        //filename只有一个文件名，没有".jack"的后缀，我只给了文件名字
        //input_path则是jack文件所在的文件夹的相对地址, 并得到初始字符序列
        init_(input_path, filename);
        //终于完成了词法分析了，简单实验过，算是可行的。
        get_token_sequence();
    }
}





class JackParser {
    static JackTokenizer tokenizer;
    static AST_Node root; //生成的抽象语法树的根节点
    static HashSet<String> basic_data_type; //表达基础数据类型的字符串
    static HashSet<String> basic_compute_doubleChar; //也就是op里的内容
        

    //对抽象语法树进行数据结构建模
    public static class AST_Node {
        String Node_type;   //该节点的类型，如果是非终结符，这个表达式才有意义
        boolean if_terminal_symbol; //是否是终结符，如果是则是true，反过来就是false了
        String Node_terminal_type;    //如果是终结符，这里的表达式就有意义了，就是终结符的类型
        String Node_terminal_value;   //如果是终结符，这里的表达式就有意义了，就是终结符的值
        ArrayList<AST_Node> child;  //抽象语法树的节点的子树
        public AST_Node() {
            child = new ArrayList<AST_Node>();
        }    
    }

    public JackParser(String input_path, String filename) throws Exception {
        basic_data_type = new HashSet<String>();
        basic_data_type.add("int");
        basic_data_type.add("char");
        basic_data_type.add("boolean");

        basic_compute_doubleChar = new HashSet<String>();
        basic_compute_doubleChar.add("+");
        basic_compute_doubleChar.add("-");
        basic_compute_doubleChar.add("*");
        basic_compute_doubleChar.add("/");
        basic_compute_doubleChar.add("&");
        basic_compute_doubleChar.add("|");
        basic_compute_doubleChar.add("<");
        basic_compute_doubleChar.add(">");
        basic_compute_doubleChar.add("=");


        tokenizer = new JackTokenizer(input_path, filename);
        root = null;
        //关键启动函数,开始启动语法分析
        Praser();
    }

    public static void Praser() throws Exception{
        //解析class，以思考递归函数的通用的方式来得到最终答案
        root = Prase_class();
        if (tokenizer.if_has_more_tokens()) {
            System.err.println("代码结构有问题");
            throw new Exception();
        }
    }

    //对标隔壁的.py文件里的那个_eat
    //解析当前的token，并且最终得到一个非终结符的AST节点
    public static AST_Node match_token(String expected_token_type, String expected_token_val) throws Exception {

        //先把这些会出错的情况都罗列好
        if (!tokenizer.if_has_more_tokens()) {
            System.err.println("意外的代码结束， 期待token:" + expected_token_type + ": " + expected_token_val);
            throw new Exception();
        }
        JackTokenizer.token_node current_token = tokenizer.get_current_token();
        //终结符拢共5种类型：StringConstant, IntegerConstant, identifier, keyword以及symbol
        if (!current_token.token_type.equals(expected_token_type)) {
            System.err.println("第" + current_token.token_line + "行, 第" + current_token.token_column + "列, " + 
            "Token类型不匹配." + "期望类型：" + expected_token_type + " 实际类型:" + current_token.token_type);
            throw new Exception(); 
        }

        // 对于整数常量，字符串常量，以及标识符，都不需要进行值的匹配(只匹配token类型)这一点要注意,这个时候第二个参数传入啥都无所谓的
        if (!current_token.token_value.equals(expected_token_val) &&
                !(expected_token_type.equals("IntegerConstant") || expected_token_type.equals("StringConstant")
                        || expected_token_type.equals("identifier"))) {
            System.err.println("第" + current_token.token_line + "行, 第" + current_token.token_column + "列, " +
                    "Token值不匹配." + "期望值：" + expected_token_val + " 实际值:" + current_token.token_value);
            throw new Exception();
        }
        
        //这一步用来生成抽象语法树
        AST_Node ast_node = new AST_Node();
        ast_node.Node_terminal_type = current_token.token_type;
        ast_node.Node_terminal_value = current_token.token_value;
        ast_node.if_terminal_symbol = true;
        //终结符就不用惦记着那个child了

        tokenizer.advance_token_index_point();
        return ast_node;
        

    }  //暂时让后面的密密麻麻的红线别这么难看



    //这是语法分析里的经典关键代码，多读一读

    //class → "class" className { classVarDec* subroutineDec* }
    public static AST_Node Prase_class() throws Exception {

        //生成AST的节点
        AST_Node current_node = new AST_Node();
        current_node.Node_type = "class";
        current_node.if_terminal_symbol = false;   //表示是非终结符，且类型是“class”，非终结符的值（写成文法的那个符号）
        //你这设置了false，后面两个AST_Node的字段就不用看了
        
        //把匹配到的终结符，都按照顺序加入到该节点的child里来
        current_node.child.add(match_token("keyword", "class"));
        //对于identifier,StringConstant以及IntegerConstant这三种，不需要任何的数值的期待，只需要类型保证一致就好
        current_node.child.add(match_token("identifier", ""));
        current_node.child.add(match_token("symbol", "{"));
        
        JackTokenizer.token_node current_token_node;

        //对field和static的变量声明的循环处理
        while (tokenizer.if_has_more_tokens()) {
            current_token_node = tokenizer.get_current_token();
            if (current_token_node.token_value.equals("static") || 
                current_token_node.token_value.equals("field") ) {
                    current_node.child.add(Prase_classVarDec());
            }
            else {
                break;
            }
        }

        //对field和static的变量声明的循环处理
        while (tokenizer.if_has_more_tokens()) {
            current_token_node = tokenizer.get_current_token();
            if (current_token_node.token_value.equals("constructor") || 
                current_token_node.token_value.equals("function")  ||
                current_token_node.token_value.equals("method")) {
                    current_node.child.add(Prase_subroutineDec());
            }
            else {
                break;
            }
        }

        current_node.child.add(match_token("symbol", "}"));

        return current_node;
        
    }

    //classVarDec → (static | field) type varName (, varName)* ;
    public static AST_Node Prase_classVarDec() throws Exception {

        AST_Node current_node = new AST_Node();
        current_node.Node_type = "classVarDec";
        current_node.if_terminal_symbol = false; //是非终结符



        //匹配static或者是field
        //我们翻看Prase_class，会发现while循环里面已经是有判断当前的表达式为static和field的了，所以这里一定是成立的
        JackTokenizer.token_node current_token_node = tokenizer.get_current_token();
        
        current_node.child.add(match_token("keyword", current_token_node.token_value));
        


        current_token_node = tokenizer.get_current_token();
        //这里，匹配的是变量的类型，也就是type，这是基本变量类型的情况
        if (basic_data_type.contains(current_token_node.token_value)) {
            current_node.child.add(match_token("keyword", current_token_node.token_value));
        }
        //current_token_node.token_type.equals("identifier")，也就是类型是衍生的类类型
        else if (current_token_node.token_type.equals("identifier")){
            current_node.child.add(match_token("identifier", ""));
        }
        else {
            System.err.println("第" + current_token_node.token_line + "行, 第" + current_token_node.token_column + "列, " + 
            "Token类型不匹配." + "期望类型：" + "基本类型或者identifier" + " 实际类型:" + current_token_node.token_type);
            throw new Exception();  
        }



        //匹配第一个变量名
        current_node.child.add(match_token("identifier", ""));



        while (tokenizer.if_has_more_tokens()) {
            current_token_node = tokenizer.get_current_token();
            if (current_token_node.token_value.equals(",")) {
                //匹配","
                current_node.child.add(match_token("symbol", ","));
                //匹配下一个变量名
                current_node.child.add(match_token("identifier", ""));
            }
            else {
                break;
            }
        }

        //匹配结尾符号
        current_node.child.add(match_token("symbol", ";"));

        return current_node;
    }

    public static AST_Node Prase_subroutineDec() throws Exception {
        //先创造抽象语法树的节点
        AST_Node current_node = new AST_Node();
        current_node.Node_type = "subroutineDec";
        current_node.if_terminal_symbol = false;  //是非终结符类型   

        
        //由于Prase_class里面已经确认过这里有constructor，function，以及method这样的token的出现
        //所以目前没必要再if一下准备报错了，匹配constructor,function以及method
        JackTokenizer.token_node current_token_node = tokenizer.get_current_token();
        current_node.child.add(match_token("keyword", current_token_node.token_value));
        

        current_token_node = tokenizer.get_current_token();
        if (current_token_node.token_value.equals("void") || 
            current_token_node.token_value.equals("int") || 
            current_token_node.token_value.equals("boolean") ||
            current_token_node.token_value.equals("char")) {
                //void和基本类型，这样的返回值的匹配
                current_node.child.add(match_token("keyword", current_token_node.token_value));
        }
        else if (current_token_node.token_type.equals("identifier")) {
            //匹配一般衍生类类型的返回值字元
            current_node.child.add(match_token("identifier", ""));
        }
        else {
            System.err.println("第" + current_token_node.token_line + "行, 第" + current_token_node.token_column + "列, " + 
            "Token类型不匹配." + "期望类型：" + "void，基本类型或identifier" + " 实际类型:" + current_token_node.token_type);
            throw new Exception();  
        }

        //匹配函数名
        current_node.child.add(match_token("identifier", ""));

        //匹配左括号"("
        current_node.child.add(match_token("symbol", "("));

        //匹配参数列表， 当然，参数列表有空的风险
        AST_Node temp = Prase_parameterList();
        if (temp != null) {
            current_node.child.add(temp);
        }

        //匹配右括号
        current_node.child.add(match_token("symbol", ")"));

        //匹配函数体
        current_node.child.add(Prase_subroutineBody());

        return current_node;

    }



    public static AST_Node Prase_parameterList() throws Exception {
        AST_Node current_node = new AST_Node();
        current_node.Node_type = "parameterList";
        current_node.if_terminal_symbol = false;  //非终结符

        JackTokenizer.token_node current_token_node = tokenizer.get_current_token();
        //如果匹配不到基本类型或者说衍生类类型，直接返回null，表述参数列表是空的
        if (!basic_data_type.contains(current_token_node.token_value) && 
            !current_token_node.token_type.equals("identifier")) {
                return null;
        }


        //这里，匹配的是函数参数的变量的类型，也就是type，这是基本变量类型的情况
        if (basic_data_type.contains(current_token_node.token_value)) {
            current_node.child.add(match_token("keyword", current_token_node.token_value));
        }
        //函数参数的类型是衍生的类类型
        else if (current_token_node.token_type.equals("identifier")){
            current_node.child.add(match_token("identifier", ""));
        }

        //匹配参数列表里的参数的名字
        current_node.child.add(match_token("identifier", ""));

        //看是否还能匹配到别的函数形参
        while (tokenizer.if_has_more_tokens()) {
            current_token_node = tokenizer.get_current_token();
            if (current_token_node.token_value.equals(",")) {
                current_node.child.add(match_token("symbol", ","));
                // 还需要匹配type才行
                current_token_node = tokenizer.get_current_token();
                if (basic_data_type.contains(current_token_node.token_value)) {
                    current_node.child.add(match_token("keyword", current_token_node.token_value));
                }
                // 函数参数的类型是衍生的类类型
                else if (current_token_node.token_type.equals("identifier")) {
                    current_node.child.add(match_token("identifier", ""));
                }
                else {
                    System.err.println(
                            "第" + current_token_node.token_line + "行, 第" + current_token_node.token_column + "列, " +
                                    "Token类型不匹配." + "期望类型：" + "type数据类型" + " 实际类型:"
                                    + current_token_node.token_type);
                    throw new Exception();
                }
                current_node.child.add(match_token("identifier", ""));
            }
        }

        return current_node;
    }




    public static AST_Node Prase_subroutineBody() throws Exception {
        AST_Node current_node = new AST_Node();
        current_node.Node_type = "subroutineBody";
        current_node.if_terminal_symbol = false;   //表示非终结符，subroutineBody

        //匹配左括号"{"
        current_node.child.add(match_token("symbol", "{"));

        JackTokenizer.token_node current_token_node;
        //匹配varDec*
        while (tokenizer.if_has_more_tokens()) {
            current_token_node = tokenizer.get_current_token();
            //如果是var起头的话，直接匹配varDec
            if (current_token_node.token_value.equals("var")) {
                current_node.child.add(Prase_varDec());
            }
            else {
                break;
            }
        }

        //接下来该匹配statements了
        AST_Node temp = Prase_statements();
        if (temp != null) {
            current_node.child.add(temp);
        }


        //匹配右括号："}"
        current_node.child.add(match_token("symbol", "}"));

        return current_node;
    }

    public static AST_Node Prase_varDec() throws Exception {
        AST_Node current_node = new AST_Node();
        current_node.Node_type = "varDec";
        current_node.if_terminal_symbol = false;

        JackTokenizer.token_node current_token_node;

        //匹配"val"
        current_node.child.add(match_token("keyword", "var"));


        //匹配type（子程序里的变量类型）
        current_token_node = tokenizer.get_current_token();
        if (current_token_node.token_value.equals("int") || 
            current_token_node.token_value.equals("boolean") ||
            current_token_node.token_value.equals("char")) {
                //void和基本类型，这样的返回值的匹配
                current_node.child.add(match_token("keyword", current_token_node.token_value));
        }
        else if (current_token_node.token_type.equals("identifier")) {
            //匹配一般衍生类类型的返回值字元
            current_node.child.add(match_token("identifier", ""));
        }
        else {
            System.err.println("第" + current_token_node.token_line + "行, 第" + current_token_node.token_column + "列, " + 
            "Token类型不匹配." + "期望类型：" + "void，基本类型或identifier" + " 实际类型:" + current_token_node.token_type);
            throw new Exception();  
        }


        //匹配varName
        current_node.child.add(match_token("identifier", ""));

        //接下来匹配(‘,’ varName)*
        while (tokenizer.if_has_more_tokens()) {
            current_token_node = tokenizer.get_current_token();
            if (current_token_node.token_value.equals(",")) {
                current_node.child.add(match_token("symbol", ","));
                current_node.child.add(match_token("identifier", ""));
            }
        }

        //匹配分号";"
        current_node.child.add(match_token("symbol", ";"));
        
        return current_node;

    }

    public static AST_Node Prase_statements() throws Exception {
        AST_Node current_node = new AST_Node();
        current_node.Node_type = "statements";
        current_node.if_terminal_symbol = false;

        JackTokenizer.token_node current_token_node;
        //循环搭配，我就说为什么这个jack语言要加上do，let这些东西了，原来是便于编译程序的开发（真省了不少力）
        while (tokenizer.if_has_more_tokens()) {
            current_token_node = tokenizer.get_current_token();
            if (current_token_node.token_value.equals("let")) {
                current_node.child.add(Prase_let());
            }
            else if (current_token_node.token_value.equals("do")) {
                current_node.child.add(Prase_do());
            }
            else if (current_token_node.token_value.equals("while")) {
                current_node.child.add(Prase_while());
            }
            else if (current_token_node.token_value.equals("return")) {
                current_node.child.add(Prase_return());
            }
            else if (current_token_node.token_value.equals("if")) {
                current_node.child.add(Prase_if());
            }
            else {
                break;
            }
        }

        return current_node;
    }


    public static AST_Node Prase_let() throws Exception {
        AST_Node current_node = new AST_Node();
        current_node.Node_type = "letStatement";
        current_node.if_terminal_symbol = false;

        JackTokenizer.token_node current_token_node;
        //匹配“let”这个终结符
        current_node.child.add(match_token("keyword", "let"));

        //匹配let表达式里的被覆盖的那个标识符表示的变量
        current_node.child.add(match_token("identifier", ""));
        
        //要保证token序列不能提前结束
        if (!tokenizer.if_has_more_tokens()) {
            current_token_node = tokenizer.get_last_token();
            System.err.println("第" + current_token_node.token_line + "行, 意外的代码结束");
            throw new Exception();
        }

        //匹配看是否存在[expression]这样的情况
        current_token_node = tokenizer.get_current_token();
        if (current_token_node.token_type.equals("(")) {
            //匹配“【”
            current_node.child.add(match_token("symbol", "["));

            //匹配表达式
            current_node.child.add(Prase_expression());

            //匹配右大括号“】”

            current_node.child.add(match_token("symbol", "]"));
        }

        //如果不是，就不存在了，开始匹配"="
        current_node.child.add(match_token("symbol", "="));

        //匹配计算的表达式结果
        current_node.child.add(Prase_expression());

        //匹配“;”
        current_node.child.add(match_token("symbol", ";"));

        return current_node;

    }

    public static AST_Node Prase_if() throws Exception {
        AST_Node current_node = new AST_Node();
        current_node.Node_type = "ifStatement";
        current_node.if_terminal_symbol = false;

        JackTokenizer.token_node current_token_node;

        //匹配if
        current_node.child.add(match_token("keyword", "if"));

        //匹配"("
        current_node.child.add(match_token("symbol", "("));

        //匹配"expression"
        current_node.child.add(Prase_expression());

        //匹配"）"
        current_node.child.add(match_token("symbol", ")"));

        //匹配“{”
        current_node.child.add(match_token("symbol", "{"));

        //匹配statements
        current_node.child.add(Prase_statements());

        //匹配“}”
        current_node.child.add(match_token("symbol", "}"));

        //确保下面的current_token_node有token可以接收 
        if (!tokenizer.if_has_more_tokens()) {
            current_token_node = tokenizer.get_last_token();
            System.err.println("第" + current_token_node.token_line + "行, 意外的代码结束");
            throw new Exception();
        }
        current_token_node = tokenizer.get_current_token();
        //如果存在这个else，那还需要继续布局
        if (current_token_node.token_value.equals("else")) {
            //匹配“else”
            current_node.child.add(match_token("keyword", "else"));
            //匹配“{”
            current_node.child.add(match_token("symbol", "{"));
            //匹配statements
            current_node.child.add(Prase_statements());
            //匹配“}”
            current_node.child.add(match_token("symbol", "}"));
        }

        return current_node;

    }

    //目前写🉐最轻松的一段函数代码
    public static AST_Node Prase_while() throws Exception {
        AST_Node current_node = new AST_Node();
        current_node.Node_type = "whileStatement";
        current_node.if_terminal_symbol = false;

        //JackTokenizer current_token_node;

        //匹配“while”
        current_node.child.add(match_token("keyword", "while"));

        //匹配“（expression）”
        current_node.child.add(match_token("symbol", "("));
        current_node.child.add(Prase_expression());
        current_node.child.add(match_token("symbol", ")"));

        //匹配{statements} 
        current_node.child.add(match_token("symbol", "{"));
        current_node.child.add(Prase_statements());
        current_node.child.add(match_token("symbol", "}"));

        return current_node;
    }

    public static AST_Node Prase_do() throws Exception {
        AST_Node current_node = new AST_Node();
        current_node.Node_type = "doStatement";
        current_node.if_terminal_symbol = false;
        
        //JackTokenizer.token_node current_token_node;

        //匹配”do“
        current_node.child.add(match_token("keyword", "do"));

        //匹配函数调用，以及表示结束的分号“;”
        current_node.child.add(Prase_subroutineCall());

        current_node.child.add(match_token("symbol", ";"));

        return current_node;

    }

    public static AST_Node Prase_return() throws Exception {
        AST_Node current_node = new AST_Node();
        current_node.Node_type = "returnStatement";

        JackTokenizer.token_node current_token_node;
        
        //匹配"return"
        current_node.child.add(match_token("keyword", "return"));

        //匹配expression?;，要么是“;”, 要么是“expression;”
        //所以，如果当前token值为";"那么一定没有expression
        //确保下面的current_token_node有token可以接收 
        if (!tokenizer.if_has_more_tokens()) {
            current_token_node = tokenizer.get_last_token();
            System.err.println("第" + current_token_node.token_line + "行, 意外的代码结束");
            throw new Exception();
        }
        //下面是判断时间
        current_token_node = tokenizer.get_current_token();
        if (current_token_node.token_value.equals(";")) {
            current_node.child.add(match_token("symbol", ";"));
            return current_node;
        } 
        else {
            current_node.child.add(Prase_expression());
            current_node.child.add(match_token("symbol", ";"));
        }
        return current_node;
    }

    public static AST_Node Prase_expression() throws Exception {
        AST_Node current_node = new AST_Node();
        current_node.Node_type = "expression";
        current_node.if_terminal_symbol = false;
        
        JackTokenizer.token_node current_token_node;

        //匹配计算的第一项，也就是term
        current_node.child.add(Prase_term());

        //要保证token序列不能提前结束
        if (!tokenizer.if_has_more_tokens()) {
            current_token_node = tokenizer.get_last_token();
            System.err.println("第" + current_token_node.token_line + "行, 意外的代码结束");
            throw new Exception();
        }
    
        
        while (tokenizer.if_has_more_tokens()) {
            current_token_node = tokenizer.get_current_token();
            //如果存在第二项，也就是op算符
            if (basic_compute_doubleChar.contains(current_token_node.token_value)) {
                current_node.child.add(match_token("symbol", current_token_node.token_value));
                current_node.child.add(Prase_expression());
            }
            else {
                break;
            }
        }
        return current_node;
    }

    //这个，那就是一路的if和else了
    public static AST_Node Prase_term()  throws Exception {
        AST_Node current_node = new AST_Node();
        current_node.Node_type = "term";
        current_node.if_terminal_symbol = false;

        JackTokenizer.token_node current_token_node;
        
        //要保证token序列不能提前结束
        if (!tokenizer.if_has_more_tokens()) {
            current_token_node = tokenizer.get_last_token();
            System.err.println("第" + current_token_node.token_line + "行, 意外的代码结束");
            throw new Exception();
        }

        current_token_node = tokenizer.get_current_token();
        //匹配IntegerConstant
        if (current_token_node.token_type.equals("IntegerConstant")) {
            current_node.child.add(match_token("IntegerConstant", ""));
        }

        //匹配StringConstant
        else if (current_token_node.token_type.equals("StringConstant")) {
            current_node.child.add(match_token("StringConstant", ""));
        }

        //匹配keywordConstant
        else if (current_token_node.token_value.equals("true") ||
                 current_token_node.token_value.equals("false") ||
                 current_token_node.token_value.equals("null") ||
                 current_token_node.token_value.equals("this")) {
            current_node.child.add(match_token("keyword", current_token_node.token_value));
        }

        //匹配varName(和varName[expression])， 以及比较隐蔽的，subroutineCall的情况
        else if (current_token_node.token_type.equals("identifier")) {

            //要保证token序列不能提前结束,继续尝试匹配varName[expression]或者是subroutineCall
            if (!tokenizer.if_has_more_tokens()) {
                current_token_node = tokenizer.get_last_token();
                System.err.println("第" + current_token_node.token_line + "行, 意外的代码结束");
                throw new Exception();
            }

            //看匹配到的到底是[expression]还是SubroutineCall，或者两者都没有,这点值得重视，关键是看后一个字符串是“[”还是“{”
            //匹配varName [expression]
            current_token_node = tokenizer.token_sequence.get(tokenizer.token_index_point + 1);
            if (current_token_node.token_value.equals("[")) {
                //先让current_token_node保持正常，且“吃掉”varName这个符号
                current_token_node = tokenizer.get_current_token();
                current_node.child.add(match_token("identifier", ""));
                current_node.child.add(match_token("symbol", "["));
                current_node.child.add(Prase_expression());
                current_node.child.add(match_token("symbol", "]"));
            }
            //匹配subroutineCall
            else if (current_token_node.token_value.equals("(") || current_token_node.token_value.equals(".")) {
                //直接开始"召唤"表达式
                current_node.child.add(Prase_subroutineCall());
            }
            //如果都不是的话，那仅仅是匹配varName了
        }

        //匹配(expression)
        else if (current_token_node.token_value.equals("(")) {
            current_node.child.add(match_token("symbol", "("));
            current_node.child.add(Prase_expression());
            current_node.child.add(match_token("symbol", ")"));
        }

        //匹配unaryOp term
        else if (current_token_node.token_value.equals("-") || 
                 current_token_node.token_value.equals("~")) {
                    current_node.child.add(match_token("symbol", current_token_node.token_value));
                    current_node.child.add(Prase_term());
        }

        else {
            current_token_node = tokenizer.get_current_token();
            System.err.println("第" + current_token_node.token_line + "行, 未解析的符号");
            throw new Exception();
        }

        return current_node;

    }

    public static AST_Node Prase_subroutineCall() throws Exception {
        AST_Node current_node = new AST_Node();
        current_node.Node_type = "subroutineCall";
        current_node.if_terminal_symbol = false;

        JackTokenizer.token_node current_token_node;
        
        //匹配函数名，或者是对象的名字
        current_node.child.add(match_token("identifier", ""));
        
        if (!tokenizer.if_has_more_tokens()) {
            current_token_node = tokenizer.get_last_token();
            System.err.println("第" + current_token_node.token_line + "行, 意外的代码结束");
            throw new Exception();
        }

        //看接下来有没有“.”
        current_token_node = tokenizer.get_current_token();
        if (current_token_node.token_value.equals(".")) {
            current_node.child.add(match_token("symbol", "."));
            //匹配真正的函数名
            current_node.child.add(match_token("identifier", ""));
        }

        //匹配(pression_List)
        current_node.child.add(match_token("symbol", "("));
        AST_Node temp = Prase_expressionList();
        if (temp != null) {
            current_node.child.add(temp);
        }
        current_node.child.add(match_token("symbol", ")"));
        
        return current_node;
    }

    public static AST_Node Prase_expressionList() throws Exception {
        AST_Node current_node = new AST_Node();
        current_node.Node_type = "expressionList";
        current_node.if_terminal_symbol = false;

        JackTokenizer.token_node current_token_node;

        if (!tokenizer.if_has_more_tokens()) {
            current_token_node = tokenizer.get_last_token();
            System.err.println("第" + current_token_node.token_line + "行, 意外的代码结束");
            throw new Exception();
        }
        
        //当然，有可能啥都没匹配到，这个时候，下一个token应该是“)”才对，如果是这种情况，直接返回空
        current_token_node = tokenizer.get_current_token();
        if (current_token_node.token_value.equals(")")) {
            return null;
        }
        
        //匹配里面的expression
        current_node.child.add(Prase_expression());

        //反复匹配(, expression)
        while (tokenizer.if_has_more_tokens()) {
            current_token_node = tokenizer.get_current_token();
            if (current_token_node.token_value.equals(",")) {
                current_node.child.add(match_token("symbol", ","));
                current_node.child.add(Prase_expression());
            }
            else {
                break;
            }
        }

        return current_node;

    }
}






























//后面的代码是让ai写的，先学习学习到时候再自己尝试复现一下子哈
//注意的关键部分：符号表这个数据结构到底是如何建模，如何管理的
//以及如何遍历AST从而最终写出完整代码







/**
 * 符号表类：用于管理Jack语言中的变量作用域和信息
 * 支持四种变量类型：STATIC, FIELD, ARG, VAR
 */
class SymbolTable {
    // 变量种类枚举
    public enum Kind {
        STATIC, FIELD, ARG, VAR, NONE // NONE表示未找到
    }

    // 内部类：存储单个符号的信息
    private static class SymbolInfo {
        String type;       // 变量类型 (int, char, boolean, 或类名)
        Kind kind;         // 变量种类
        int index;         // 变量在该种类中的索引
    }

    //String对应的是变量的名字
    private HashMap<String, SymbolInfo> classScope;  // 类级作用域 (static, field)
    private HashMap<String, SymbolInfo> subroutineScope; // 子程序级作用域 (arg, var)
    private int staticIndex, fieldIndex, argIndex, varIndex; // 各类型的索引计数器

    /**
     * 构造函数：初始化符号表
     */
    public SymbolTable() {
        classScope = new HashMap<>();
        subroutineScope = new HashMap<>();
        staticIndex = fieldIndex = argIndex = varIndex = 0;
    }

    /**
     * 开始一个新的子程序作用域（清空之前的arg和var）
     */
    public void startSubroutine() {
        subroutineScope.clear();
        argIndex = varIndex = 0;
    }

    /**
     * 定义一个新变量
     * @param name 变量名
     * @param type 变量类型
     * @param kind 变量种类
     */
    public void define(String name, String type, Kind kind) {
        SymbolInfo info = new SymbolInfo();
        info.type = type;
        info.kind = kind;
        
        // 根据种类分配索引
        switch (kind) {
            case STATIC: info.index = staticIndex++; break;
            case FIELD:  info.index = fieldIndex++;  break;
            case ARG:    info.index = argIndex++;    break;
            case VAR:    info.index = varIndex++;    break;
            default:
                break;
        }

        // 根据种类放入对应作用域
        if (kind == Kind.STATIC || kind == Kind.FIELD) {
            classScope.put(name, info);
        } else {
            subroutineScope.put(name, info);
        }
    }

    /**
     * 获取变量在其种类中的数量
     */
    public int varCount(Kind kind) {
        switch (kind) {
            case STATIC: return staticIndex;
            case FIELD:  return fieldIndex;
            case ARG:    return argIndex;
            case VAR:    return varIndex;
            default:     return 0;
        }
    }

    /**
     * 查找变量的种类
     */
    public Kind kindOf(String name) {
        if (subroutineScope.containsKey(name)) return subroutineScope.get(name).kind;
        if (classScope.containsKey(name)) return classScope.get(name).kind;
        return Kind.NONE;
    }

    /**
     * 查找变量的类型
     */
    public String typeOf(String name) {
        if (subroutineScope.containsKey(name)) return subroutineScope.get(name).type;
        if (classScope.containsKey(name)) return classScope.get(name).type;
        return "";
    }

    /**
     * 查找变量的索引
     */
    public int indexOf(String name) {
        if (subroutineScope.containsKey(name)) return subroutineScope.get(name).index;
        if (classScope.containsKey(name)) return classScope.get(name).index;
        return -1;
    }
}






/**
 * VM代码写入类：封装所有VM指令的生成
 * 输出符合Nand2Tetris规范的VM语言
 */
class VMWriter {
    private FileWriter writer;

    /**
     * 构造函数：打开输出文件
     * @param outputPath 输出文件路径
     */
    public VMWriter(String outputPath) throws IOException {
        writer = new FileWriter(outputPath);
    }

    /**
     * 写入内存访问指令 (push/pop)
     * @param segment 段名 (constant, argument, local, static, this, that, pointer, temp)
     * @param index 索引
     */
    public void writePush(String segment, int index) throws IOException {
        writer.write("push " + segment + " " + index + "\n");
    }

    public void writePop(String segment, int index) throws IOException {
        writer.write("pop " + segment + " " + index + "\n");
    }

    /**
     * 写入算术逻辑指令
     * @param command 命令 (add, sub, neg, eq, gt, lt, and, or, not)
     */
    public void writeArithmetic(String command) throws IOException {
        writer.write(command + "\n");
    }

    /**
     * 写入标签
     */
    public void writeLabel(String label) throws IOException {
        writer.write("label " + label + "\n");
    }

    /**
     * 写入无条件跳转
     */
    public void writeGoto(String label) throws IOException {
        writer.write("goto " + label + "\n");
    }

    /**
     * 写入条件跳转 (栈顶为false则跳转)
     */
    public void writeIf(String label) throws IOException {
        writer.write("if-goto " + label + "\n");
    }

    /**
     * 写入函数调用
     * @param name 函数名 (类名.函数名)
     * @param nArgs 参数个数
     */
    public void writeCall(String name, int nArgs) throws IOException {
        writer.write("call " + name + " " + nArgs + "\n");
    }

    /**
     * 写入函数声明
     * @param name 函数名
     * @param nLocals 局部变量个数
     */
    public void writeFunction(String name, int nLocals) throws IOException {
        writer.write("function " + name + " " + nLocals + "\n");
    }

    /**
     * 写入返回指令
     */
    public void writeReturn() throws IOException {
        writer.write("return\n");
    }

    /**
     * 关闭文件
     */
    public void close() throws IOException {
        writer.close();
    }
}




/**
 * 编译引擎核心类：遍历JackParser生成的AST，生成VM代码
 * 修复点：
 * 1. 新增compileVarDec方法，真正将局部变量填入符号表
 * 2. 重构subroutine编译逻辑，将varDec的"填表+计数"合并，避免逻辑割裂
 * 3. 修正注释误导问题，所有注释与代码逻辑完全一致
 * 4. 保留所有核心功能，仅优化varDec处理流程
 */
class CompilationEngine {
    // 核心成员变量
    private JackParser.AST_Node astRoot;       // 输入的抽象语法树根节点
    private SymbolTable symbolTable;            // 符号表（管理变量作用域/类型/索引）
    private VMWriter vmWriter;                  // VM代码写入器（封装VM指令输出）
    private String className;                    // 当前编译的类名（用于方法/函数全名）
    private int labelCounter;                    // 生成唯一标签的计数器（if/while控制流用）

    /**
     * 构造函数：初始化编译引擎
     * @param root 语法分析器生成的AST根节点
     * @param outputVMFilePath 输出的.vm文件路径（如 "output/Main.vm"）
     */
    public CompilationEngine(JackParser.AST_Node root, String outputVMFilePath) throws IOException {
        this.astRoot = root;
        this.symbolTable = new SymbolTable();
        this.vmWriter = new VMWriter(outputVMFilePath);
        this.labelCounter = 0; // 标签计数器从0开始，保证每个标签唯一
    }

    /**
     * 编译入口：处理整个class节点，驱动全流程
     */
    //仅仅是提取了这里的类名，然后再简单递归遍历一下，不是很难嘛。
    public void compileClass() throws IOException {
        // class → "class" className { classVarDec* subroutineDec* }
        JackParser.AST_Node classNode = astRoot;
        
        // 1. 提取类名（class节点的第2个子节点，索引1）
        className = getTerminalValue(classNode.child.get(1));
        
        // 2. 编译所有类变量声明（static/field）
        int i = 3; // 跳过 "class" (0)、className (1)、"{" (2)
        while (i < classNode.child.size() && "classVarDec".equals(classNode.child.get(i).Node_type)) {
            compileClassVarDec(classNode.child.get(i));
            i++;
        }

        // 3. 编译所有子程序（constructor/function/method）
        while (i < classNode.child.size() && "subroutineDec".equals(classNode.child.get(i).Node_type)) {
            compileSubroutine(classNode.child.get(i));
            i++;
        }

        // 4. 关闭VM写入器，确保内容写入文件
        vmWriter.close();
    }

    // ------------------------------
    // 类变量声明编译（static/field）
    // ------------------------------
    /**
     * 编译类级变量声明（static/field），填入符号表
     * @param node classVarDec节点
     */
    private void compileClassVarDec(JackParser.AST_Node node) {
        // classVarDec → (static | field) type varName (, varName)* ;
        // 1. 确定变量种类（static/field）
        SymbolTable.Kind kind = getTerminalValue(node.child.get(0)).equals("static") 
                                ? SymbolTable.Kind.STATIC 
                                : SymbolTable.Kind.FIELD;
        // 2. 获取变量类型（int/char/boolean/类名）
        String type = getTerminalValue(node.child.get(1));
        
        // 3. 遍历所有变量名，填入符号表
        int i = 2; // 从第3个子节点开始（跳过 static/field 和 type）
        while (i < node.child.size()) {
            JackParser.AST_Node child = node.child.get(i);
            // 只处理标识符节点（变量名）
            if ("identifier".equals(child.Node_terminal_type)) {
                String varName = getTerminalValue(child);
                symbolTable.define(varName, type, kind); // 填入符号表
            }
            i++;
        }
    }

    // ------------------------------
    // 子程序编译（constructor/function/method）
    // ------------------------------
    /**
     * 编译子程序（构造函数/函数/方法），核心逻辑：
     * 1. 初始化子程序作用域
     * 2. 处理参数列表，填入符号表
     * 3. 预扫描varDec，填表+计数
     * 4. 生成function指令
     * 5. 处理构造函数/方法的特殊setup
     * 6. 编译子程序体（statements）
     */
    private void compileSubroutine(JackParser.AST_Node node) throws IOException {
        // 1. 重置子程序作用域（清空arg/var，保留static/field）
        symbolTable.startSubroutine();
        // 2. 提取子程序基础信息
        String subroutineType = getTerminalValue(node.child.get(0)); // constructor/function/method
        String subroutineName = getTerminalValue(node.child.get(2)); // 子程序名
        String fullSubroutineName = className + "." + subroutineName; // 全限定名（类名.方法名）

        // 3. 处理method的隐含this参数（method的第一个参数是this，类型为当前类）
        if ("method".equals(subroutineType)) {
            symbolTable.define("this", className, SymbolTable.Kind.ARG);
        }

        // 4. 编译参数列表，填入符号表
        for (JackParser.AST_Node child : node.child) {
            if ("parameterList".equals(child.Node_type)) {
                compileParameterList(child);
            }
        }

        // 5. 找到subroutineBody节点（函数体）
        JackParser.AST_Node subroutineBody = null;
        for (JackParser.AST_Node child : node.child) {
            if ("subroutineBody".equals(child.Node_type)) {
                subroutineBody = child;
            }
        }

        // 6. 预扫描subroutineBody，处理所有varDec：填表+统计局部变量数
        //    关键修复：这里同时完成"填入符号表"和"计数"，避免逻辑割裂
        int nLocals = 0;
        for (JackParser.AST_Node child : subroutineBody.child) {
            if ("varDec".equals(child.Node_type)) {
                // 6.1 编译varDec，将变量填入符号表
                compileVarDec(child);
                // 6.2 统计该varDec中的变量个数（用于nLocals）
                for (JackParser.AST_Node varChild : child.child) {
                    if ("identifier".equals(varChild.Node_terminal_type)) {
                        nLocals++;
                    }
                }
            }
        }

        // 7. 生成function指令（VM要求必须在函数开头，且指定局部变量数）
        vmWriter.writeFunction(fullSubroutineName, nLocals);

        //这里的知识得学习，得思考哇
        // 8. 构造函数/方法的特殊初始化逻辑
        if ("constructor".equals(subroutineType)) {
            // 构造函数：分配内存 → 将地址赋值给this（pointer 0）
            int fieldCount = symbolTable.varCount(SymbolTable.Kind.FIELD); // field变量总数 = 需分配的内存数
            vmWriter.writePush("constant", fieldCount); // 压入内存大小
            vmWriter.writeCall("Memory.alloc", 1);      // 调用内存分配函数
            vmWriter.writePop("pointer", 0);            // 将新对象地址设为this
        } else if ("method".equals(subroutineType)) {
            // 方法：将隐含的this参数（arg 0）赋值给pointer 0
            vmWriter.writePush("argument", 0); // 压入this参数
            vmWriter.writePop("pointer", 0);   // 设为this段基址
        }

        // 9. 正式编译子程序体（statements）
        compileSubroutineBody(subroutineBody);
    }

    /**
     * 编译参数列表，填入符号表（arg类型）
     * @param node parameterList节点
     */
    private void compileParameterList(JackParser.AST_Node node) {
        if (node == null) return; // 参数列表为空，直接返回
        
        int i = 0;
        while (i < node.child.size()) {
            // 提取参数类型（基本类型/类名）
            String type = getTerminalValue(node.child.get(i++));
            // 提取参数名
            String name = getTerminalValue(node.child.get(i++));
            // 填入符号表（种类为ARG）
            symbolTable.define(name, type, SymbolTable.Kind.ARG);
            // 跳过逗号（如果有）
            if (i < node.child.size() && ",".equals(getTerminalValue(node.child.get(i)))) {
                i++;
            }
        }
    }

    /**
     * 编译局部变量声明（var），核心：将变量填入符号表（VAR类型）
     * 注意：varDec不生成VM代码，仅更新符号表
     * @param node varDec节点
     */
    private void compileVarDec(JackParser.AST_Node node) {
        // varDec → var type varName (, varName)* ;
        // 1. 提取变量类型（var节点的第2个子节点，索引1）
        String type = getTerminalValue(node.child.get(1));
        
        // 2. 遍历所有变量名，填入符号表
        int i = 2; // 从第3个子节点开始（跳过var和type）
        while (i < node.child.size()) {
            JackParser.AST_Node child = node.child.get(i);
            if ("identifier".equals(child.Node_terminal_type)) {
                String varName = getTerminalValue(child);
                // 填入符号表（种类为VAR：局部变量）
                symbolTable.define(varName, type, SymbolTable.Kind.VAR);
            }
            i++;
        }
    }

    /**
     * 编译子程序体（{ varDec* statements }）
     * 注意：varDec已在compileSubroutine中预处理（填表+计数），这里仅编译statements
     */
    private void compileSubroutineBody(JackParser.AST_Node node) throws IOException {
        for (JackParser.AST_Node child : node.child) {
            if ("statements".equals(child.Node_type)) {
                compileStatements(child); // 编译语句序列
            }
        }
    }

    // ------------------------------
    // 语句编译（let/if/while/do/return）
    // ------------------------------
    /**
     * 编译语句序列（statements → letStatement | ifStatement | whileStatement | doStatement | returnStatement）
     */
    private void compileStatements(JackParser.AST_Node node) throws IOException {
        for (JackParser.AST_Node stmt : node.child) {
            switch (stmt.Node_type) {
                case "letStatement":    compileLet(stmt); break;
                case "ifStatement":     compileIf(stmt); break;
                case "whileStatement":  compileWhile(stmt); break;
                case "doStatement":     compileDo(stmt); break;
                case "returnStatement": compileReturn(stmt); break;
            }
        }
    }

    /**
     * 编译let语句（普通变量/数组赋值）
     * letStatement → let varName ([ expression ])? = expression ;
     */
    private void compileLet(JackParser.AST_Node node) throws IOException {
        /*
        下面的代码，要多注意学习学习 
        */

        String varName = getTerminalValue(node.child.get(1)); // 被输入的变量名字
        boolean isArray = false; // 是否是数组赋值（varName[exp]）
        int expIndex = 3; // 等号右侧expression的默认索引

        // 处理数组赋值：varName[exp]
        if (node.child.size() > 4 && "[".equals(getTerminalValue(node.child.get(2)))) {
            isArray = true;
            // 1. 压入数组基址（varName）
            pushVar(varName);
            // 2. 编译索引表达式，压入栈(目的在于假设，这个递归程序运行完之后，最终这个表达式的结果入栈)
            compileExpression(node.child.get(3));
            // 3. 基址+索引 = 目标地址（栈顶）
            vmWriter.writeArithmetic("add");
            expIndex = 6; // 等号右侧expression索引后移
        }

        // 编译等号右侧的expression（结果压入栈）
        compileExpression(node.child.get(expIndex));

        // 处理赋值逻辑
        if (isArray) {
            // 数组赋值：栈顶=值，栈次顶=目标地址 → 需借助temp/pointer中转
            vmWriter.writePop("temp", 0);    // 暂存值到temp 0
            vmWriter.writePop("pointer", 1); // 目标地址设为that段基址
            vmWriter.writePush("temp", 0);   // 取回值
            vmWriter.writePop("that", 0);    // 存入目标地址
        } else {
            // 普通变量赋值：直接弹出栈顶到变量
            popVar(varName);
        }
    }

    /**
     * 编译if语句（支持else分支）
     * ifStatement → if ( exp ) { statements } ( else { statements } )?
     */
    private void compileIf(JackParser.AST_Node node) throws IOException {
        // 生成唯一标签（避免冲突）
        String labelFalse = "IF_FALSE_" + labelCounter;
        String labelEnd = "IF_END_" + labelCounter++;

        // 1. 编译条件表达式
        compileExpression(node.child.get(2));
        //下面部分，纯是ai犯病搞错了
        // // 2. 取反（VM的if-goto是"假则跳"，需适配）
        // vmWriter.writeArithmetic("not");
        vmWriter.writeIf(labelFalse);

        // 3. 编译if块
        compileStatements(node.child.get(5));
        vmWriter.writeGoto(labelEnd); // 跳过else块

        // 4. 编译else块（如果有）
        vmWriter.writeLabel(labelFalse);
        if (node.child.size() > 7) { // 存在else分支
            compileStatements(node.child.get(9));
        }

        // 5. 结束标签
        vmWriter.writeLabel(labelEnd);
    }

    /**
     * 编译while语句
     * whileStatement → while ( exp ) { statements }
     */
    private void compileWhile(JackParser.AST_Node node) throws IOException {
        String labelExp = "WHILE_EXP_" + labelCounter++;
        String labelEnd = "WHILE_END_" + labelCounter++;

        // 1. 条件判断标签
        vmWriter.writeLabel(labelExp);
        // 2. 编译条件表达式
        compileExpression(node.child.get(2));
        vmWriter.writeIf(labelEnd);

        // 4. 编译循环体
        compileStatements(node.child.get(5));
        // 5. 跳回条件判断
        vmWriter.writeGoto(labelExp);

        // 6. 循环结束标签
        vmWriter.writeLabel(labelEnd);
    }

    /**
     * 编译do语句（子程序调用，丢弃返回值）
     * doStatement → do subroutineCall ;
     */
    private void compileDo(JackParser.AST_Node node) throws IOException {
        // 1. 编译子程序调用（结果压入栈）
        compileSubroutineCall(node.child.get(1));
        // 2. do语句丢弃返回值（pop到temp 0）
        vmWriter.writePop("temp", 0);
    }

    /**
     * 编译return语句（支持void/带返回值）
     * returnStatement → return ( expression )? ;
     */
    //无论如何，最终，return总是会返回一个值，给上一个调用它的函数到其栈顶
    private void compileReturn(JackParser.AST_Node node) throws IOException {
        if (node.child.size() == 2) { // 仅 return + ; → void返回
            vmWriter.writePush("constant", 0); // 压入0作为默认返回值
        } else { // 带返回值 → 编译expression
            compileExpression(node.child.get(1));
        }
        vmWriter.writeReturn(); // 生成return指令
    }

    // ------------------------------
    // 表达式编译（expression/term/subroutineCall）
    // ------------------------------
    /**
     * 编译表达式（expression → term ( op term )*）
     */
    //term1 op1 term2 op2 term3 op3 term4,按照这个架势，应该永远都是((term1 op1 term2) op2 term3) op3 term4 
    private void compileExpression(JackParser.AST_Node node) throws IOException {
        // 编译第一个term
        compileTerm(node.child.get(0));

        // 编译后续的op+term
        int i = 1;
        while (i < node.child.size()) {
            String op = getTerminalValue(node.child.get(i)); // 运算符
            compileTerm(node.child.get(i+1)); // 第二个term

            // 运算符转VM指令
            switch (op) {
                case "+": vmWriter.writeArithmetic("add"); break;
                case "-": vmWriter.writeArithmetic("sub"); break;
                case "*": vmWriter.writeCall("Math.multiply", 2); break; // 调用Math库
                case "/": vmWriter.writeCall("Math.divide", 2); break;   // 调用Math库
                case "&": vmWriter.writeArithmetic("and"); break;
                case "|": vmWriter.writeArithmetic("or"); break;
                case "<": vmWriter.writeArithmetic("lt"); break;
                case ">": vmWriter.writeArithmetic("gt"); break;
                case "=": vmWriter.writeArithmetic("eq"); break;
            }
            i += 2; // 跳过op和term，处理下一组
        }
    }

    /**
     * 编译项（term → 常量/变量/数组/子程序调用/(expression)/一元运算符）
     */
    //这部分才是真正最难的，要充分地理解哈
    private void compileTerm(JackParser.AST_Node node) throws IOException {
        //得到语法树第一个子节点
        JackParser.AST_Node firstChild = node.child.get(0);
        if (firstChild.if_terminal_symbol) { // 终结符节点
            String type = firstChild.Node_terminal_type;
            String val = firstChild.Node_terminal_value;

            switch (type) {
                case "IntegerConstant": // 整数常量 → push constant N
                    vmWriter.writePush("constant", Integer.parseInt(val));
                    break;
                case "StringConstant": // 字符串常量 → 调用String.new + appendChar
                    vmWriter.writePush("constant", val.length());
                    vmWriter.writeCall("String.new", 1);
                    for (char c : val.toCharArray()) {
                        vmWriter.writePush("constant", (int) c);
                        vmWriter.writeCall("String.appendChar", 2);
                    }
                    break;
                case "keyword": // 关键字常量（true/false/null/this）
                    if ("true".equals(val)) {
                        vmWriter.writePush("constant", 0);
                        vmWriter.writeArithmetic("neg"); // true用-1表示
                    } else if ("false".equals(val) || "null".equals(val)) {
                        vmWriter.writePush("constant", 0); // false/null用0表示
                    } else if ("this".equals(val)) {
                        vmWriter.writePush("pointer", 0); // this对应pointer 0
                    }
                    break;
                case "identifier": // 变量/数组/子程序调用
                    if (node.child.size() > 1) {
                        JackParser.AST_Node next = node.child.get(1);
                        if ("[".equals(getTerminalValue(next))) { // 数组访问 varName[exp]
                            pushVar(val); // 压入数组基址
                            compileExpression(node.child.get(2)); // 编译索引
                            vmWriter.writeArithmetic("add"); // 基址+索引
                            vmWriter.writePop("pointer", 1); // 设为that
                            vmWriter.writePush("that", 0); // 取值
                        } else if ("(".equals(getTerminalValue(next)) || ".".equals(getTerminalValue(next))) {
                            compileSubroutineCall(node); // 子程序调用
                        }
                    } else { // 普通变量 → push
                        pushVar(val);
                    }
                    break;
                case "symbol": // 括号/一元运算符
                    if ("(".equals(val)) { // (expression)
                        compileExpression(node.child.get(1));
                    } else if ("-".equals(val)) { // -term → neg
                        compileTerm(node.child.get(1));
                        vmWriter.writeArithmetic("neg");
                    } else if ("~".equals(val)) { // ~term → not
                        compileTerm(node.child.get(1));
                        vmWriter.writeArithmetic("not");
                    }
                    break;
            }
        }
    }

    /**
     * 编译子程序调用（subroutineCall → 函数调用/方法调用）
     */
    private void compileSubroutineCall(JackParser.AST_Node node) throws IOException {
        String firstIdentifier = getTerminalValue(node.child.get(0));
        String functionName;
        int nArgs = 0;

        // 情况1：xxx.yyy(...) → 类函数/对象方法
        if (node.child.size() > 1 && ".".equals(getTerminalValue(node.child.get(1)))) {
            String secondIdentifier = getTerminalValue(node.child.get(2));
            SymbolTable.Kind kind = symbolTable.kindOf(firstIdentifier);

            if (kind == SymbolTable.Kind.NONE) { // xxx是类名 → 函数调用
                functionName = firstIdentifier + "." + secondIdentifier;
            } else { // xxx是变量 → 方法调用（this=xxx）
                pushVar(firstIdentifier); // 压入this
                nArgs++;
                String type = symbolTable.typeOf(firstIdentifier);
                functionName = type + "." + secondIdentifier;
            }

            // 编译参数列表
            if (node.child.size() > 4 && "expressionList".equals(node.child.get(4).Node_type)) {
                nArgs += compileExpressionList(node.child.get(4));
            }
        } else { // 情况2：yyy(...) → 本类方法调用（this=当前对象）
            vmWriter.writePush("pointer", 0); // 压入this
            nArgs++;
            functionName = className + "." + firstIdentifier;

            // 编译参数列表
            if (node.child.size() > 2 && "expressionList".equals(node.child.get(2).Node_type)) {
                nArgs += compileExpressionList(node.child.get(2));
            }
        }

        // 生成call指令
        vmWriter.writeCall(functionName, nArgs);
    }

    /**
     * 编译表达式列表，返回参数个数
     */
    private int compileExpressionList(JackParser.AST_Node node) throws IOException {
        if (node == null) return 0;
        int count = 0;
        for (JackParser.AST_Node child : node.child) {
            if ("expression".equals(child.Node_type)) {
                compileExpression(child);
                count++;
            }
        }
        return count;
    }

    // ------------------------------
    // 辅助方法（工具函数）
    // ------------------------------
    /**
     * 提取终结符节点的值
     * @param node AST节点（必须是终结符）
     * @return 节点的值（如 "int"、"x"、"+"）
     */
    private String getTerminalValue(JackParser.AST_Node node) {
        if (node.if_terminal_symbol) {
            return node.Node_terminal_value;
        }
        return "";
    }

    /**
     * 将变量压入栈（查符号表，生成push指令）
     */
    private void pushVar(String name) throws IOException {
        SymbolTable.Kind kind = symbolTable.kindOf(name);
        int index = symbolTable.indexOf(name);
        String segment = kindToSegment(kind);
        vmWriter.writePush(segment, index);
    }

    /**
     * 将栈顶弹出到变量（查符号表，生成pop指令）
     */
    private void popVar(String name) throws IOException {
        SymbolTable.Kind kind = symbolTable.kindOf(name);
        int index = symbolTable.indexOf(name);
        String segment = kindToSegment(kind);
        vmWriter.writePop(segment, index);
    }

    /**
     * 符号表Kind转VM段名
     */
    private String kindToSegment(SymbolTable.Kind kind) {
        switch (kind) {
            case STATIC: return "static";
            case FIELD:  return "this";   // field对应this段
            case ARG:    return "argument";
            case VAR:    return "local";  // var对应local段
            default:     return "";
        }
    }
}