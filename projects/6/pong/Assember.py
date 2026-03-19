import sys

C_type_result1 = {"0":"0101010","1":"0111111","-1":"0111010","D":"0001100",
                 "A":"0110000","!D":"0001101","!A":"0110001","-D":"0001111",
                 "-A":"0110011","D+1":"0011111","A+1":"0110111","D-1":"0001110",
                 "A-1":"0110010","D+A":"0000010","D-A":"0010011","A-D":"0000111",
                 "D&A":"0000000","D|A":"0010101","M":"1110000","!M":"1110001",
                 "-M":"1110011","M+1":"1110111","M-1":"1110010","D+M":"1000010",
                 "D-M":"1010011","M-D":"1000111","D&M":"1000000","D|M":"1010101"}
C_type_result2 = {'A':"100", "M":"001", "D":"010", "AM":"101", "AD":"110", "MD":"011",
                  "AMD":"111", "0":"000"}
C_type_result3 = {'':"000", 'JGT':"001", 'JEQ':"010", 'JGE':"011", 'JLT':"100", 'JNE':"101",
                  'JLE':"110", 'JMP':"111"}

cnt = 1   #代表代码行数
cntt = 0  #jump需要的那个输出
FigureTable = {
    "SP":     0,
    "LCL":    1,
    "ARG":    2,
    "THIS":   3,
    "THAT":   4,
    "R0":     0,
    "R1":     1,
    "R2":     2,
    "R3":     3,
    "R4":     4,
    "R5":     5,
    "R6":     6,
    "R7":     7,
    "R8":     8,
    "R9":     9,
    "R10":    10,
    "R11":    11,
    "R12":    12,
    "R13":    13,
    "R14":    14,
    "R15":    15,

    # 外设地址（固定硬件映射）
    "SCREEN": 16384,# 屏幕显存起始地址（整个显存占16384~24575）
    "KBD":    24576 # 键盘输入寄存器（读此地址获取按键码，无按键时为0）
}
BeforeFigureTable = {
    "SP":     0,
    "LCL":    1,
    "ARG":    2,
    "THIS":   3,
    "THAT":   4,
    "R0":     0,
    "R1":     1,
    "R2":     2,
    "R3":     3,
    "R4":     4,
    "R5":     5,
    "R6":     6,
    "R7":     7,
    "R8":     8,
    "R9":     9,
    "R10":    10,
    "R11":    11,
    "R12":    12,
    "R13":    13,
    "R14":    14,
    "R15":    15,

    # 外设地址（固定硬件映射）
    "SCREEN": 16384,# 屏幕显存起始地址（整个显存占16384~24575）
    "KBD":    24576 # 键盘输入寄存器（读此地址获取按键码，无按键时为0）
}
LabelTable = {}
figureNum = 0
A_state_mechine = {'As0':['As1', 'As2', 'As1', 'Asx'], 'As1':['As1', 'Asx', 'Asx', 'Asx'],
                   'As2':['As2', 'As2', 'Asx', 'Asx']}
#下标0：数字0-9，
#下标1：小写或者大写字母或者下划线_或者.或者：
#下标2：空格或者制表
#下标3：其他
def main():
    global cnt, cntt, FigureTable
    file = open("Pong.asm", "r")
    file_out = open("output.txt", "w")
    lines = file.readlines()
    #第一遍循环
    for line in lines:
        #最后一行的末尾是没有这个“\n”的，我们手动加上
        if not line.endswith("\n"):
            line += "\n"
        line1 = line.strip()[:-1]
        if line.startswith("//") or line1 == "":
            cnt += 1
            continue
        #这里不仅检查，还会去掉回车，制表以及空格这些东西(回车键肯定在最后面,且仅有一个，可以上来就去掉)
        #如果有@就去掉@
        type, line = GetIfAorC(line)
        if type == 0:   #汇编代码编码有问题
            print("There is an errer in your line", cnt, ":  ", line)
            return
        elif type == 1:  #汇编代码编码没有问题，是A-指令
            cnt += 1
            cntt += 1
        elif type == 2:  #汇编代码没有问题，是C-指令
            cnt += 1
            cntt += 1
        if type == 3:  # 代表是标签
            cnt += 1  # 这个时候cntt不加1，这是因为执行jump跳转时以此值为基础
            LabelTable[line] = cntt
    #处理一下LabelTable与FigureTable之间的关系
    for figure in FigureTable:
        if figure in LabelTable and not figure in BeforeFigureTable:
            FigureTable[figure] = LabelTable[figure]
    cnt = 1
    cntt = 0
    print("hello world")
    #第二遍循环(好tmSB的代码啊，早知道就听书上的内容了)
    for line in lines:
        line_copy = line
        # 最后一行的末尾是没有这个“\n”的，我们手动加上
        if not line.endswith("\n"):
            line += "\n"
        line1 = line.strip()[:-1]
        if line.startswith("//") or line1 == "":
            cnt += 1
            continue
            # 这里不仅检查，还会去掉回车，制表以及空格这些东西(回车键肯定在最后面,且仅有一个，可以上来就去掉)
            # 如果有@就去掉@
        type, line = GetIfAorC(line)

        if type == 0:   #汇编代码编码有问题
            print("There is an errer in your line", cnt, ":  ", line)
            return
        elif type == 1:  #汇编代码编码没有问题，是A-指令
            cnt += 1
            cntt += 1
            code = GetAMachine_code(line) + "\n"
            file_out.write(code)
            #感觉是别人的问题了，这是因为变量ponggame.0的内存的地址竟然被放在了16格处，和我们的约定完全相悖了
            if cntt == 4524 or cntt == 4525 or cntt == 4523:
                print(code, "-", line_copy, cntt)
        elif type == 2:  #汇编代码没有问题，是C-指令
            cnt += 1
            cntt += 1
            code = GetCMachine_code(line) + "\n"
            file_out.write(code)
            if cntt == 4524 or cntt == 4525 or cntt == 4523:
                print(code, "-", line_copy, "-", cntt)

    print(FigureTable["ponggame.0"])





#最难的一步，词法分析程序
def GetIfAorC(line):
    global A_state_mechine, figureNum, FigureTable
    #把最后面的回车去掉
    line = line[:-1]
    #去掉该行的注释
    line = line.split('//')[0]
    # 把最前面的空格和制表去掉
    line = line.strip(" ")
    x = [0, 0, 0]
    if line.startswith('('):
        x[2] = 1
    elif line.startswith('@'):
        x[0] = 1
    elif line.startswith('A') or line.startswith('D') or line.startswith('M') or line.startswith('0'):
        x[1] = 1
    cnt = 0
    for i in x:
        if i == 1:
           cnt += 1
    #直接可以判定这段代码不对
    if cnt == 0:
        return 0, line
    #正式开始词法分析判定
    # 表示A-指令的情况
    Astate = "As0"
    if x[0] == 1:
        #去掉@
        line = line[1:]
        #去掉空格和制表
        for i in line:
            if i == ' ' or i == '\t':
                line = line[1:]
            else:
                break
        #开始状态转移方程的构建过程
        for i in line:
            At = 3
            if i.isdigit():
                At = 0
            elif i.isalpha() or i in "_.:$":
                At = 1
            elif i == ' ' or i == '\t':
                At = 3
            Astate = A_state_mechine[Astate][At]
            if Astate == 'Asx':
                return 0, line
        if Astate == 'As2' and line not in FigureTable:
            #如果是一个没有见过的新的变量，这里加入进来这个变量+标签的字典里面来，其键对应的值
            #如果是变量，则是对应内存地址。如果是标签，则对应唯一跳转标签所在的指令行数（后面会优化的）
            FigureTable[line] = figureNum + 1024
            figureNum += 1
            return 1, line.replace(" ", "")
        elif Astate == "As1" or Astate == "As2":
            return 1, line.replace(" ", "")
        return 0, line


    #判断此时是否是标签伪指令
    if x[2] == 1:
        if not line.endswith(')'):
            return 0, line
        line_content = line[1:-1]
        xnt = 0
        isLegal = True
        for i in line_content:
            if xnt == 0:
                if not (i.isalpha() or i in "_.:$"):
                    return 0, line_content
                xnt += 1
            if not (i.isalnum() or i in "_.:$"):
                    isLegal = False
        if isLegal:
            return 3, line_content.replace(" ", "")
    #此时判断是否是C指令
    if x[1] == 1:
        line_clean = line.strip()
        if '=' in line_clean:
            dest_part, rest_part = line_clean.split('=')
            # dest合法性：只能是合法dest集合（空/AMD/M/D/AD/AM/MD）
            valid_dest = {'', 'M', 'D', 'MD', 'A', 'AM', 'AD', 'AMD'}
            if dest_part not in valid_dest:
                return 0, line  # dest非法→出错
        else:
            dest_part = ''  # 无=则dest为空（合法）
            rest_part = line_clean  # 全量作为comp;jump部分

            # 第二步：拆comp和jump（按;拆分，有;则右边是jump，无则jump为空）
        if ';' in rest_part:
            comp_part, jump_part = rest_part.split(';')
            # jump合法性：只能是合法jump集合（空/JGT/JEQ/JGE/JLT/JNE/JLE/JMP）
            valid_jump = {'', 'JGT', 'JEQ', 'JGE', 'JLT', 'JNE', 'JLE', 'JMP'}
            if jump_part not in valid_jump:
                return 0, line  # jump非法→出错
        else:
            jump_part = ''  # 无;则jump为空（合法）
            comp_part = rest_part  # 剩余部分作为comp

            # 第三步：判comp合法性（C指令核心，必须存在且合法）
        valid_comp = {
            '0', '1', '-1', 'D', 'A', '!D', '!A', '-D', '-A', 'D+1', 'A+1', 'D-1', 'A-1',
            'D+A', 'D-A', 'A-D', 'D&A', 'D|A', 'M', '!M', '-M', 'M+1', 'M-1',
            'D+M', 'D-M', 'M-D', 'D&M', 'D|M'
        }
        if comp_part in valid_comp:
            return 2, line  # 所有部分合法→是C指令（输出2）

    return 0, line

def GetAMachine_code(line):
    if line.isdigit():
        code = bin(int(line))[2:]
    else:
        code = bin(int(FigureTable[line]))[2:]
    while len(code) < 16:
        code = "0" + code
    return code

def GetCMachine_code(line):
    code = "111"
    if ";" in line:
        left, right = line.split(";")
        if "=" in left:
            a, b = left.split("=")
            code += C_type_result1[b]
            code += C_type_result2[a]
            code += C_type_result3[right]
        else:
            code += C_type_result1[left]
            code += "000"
            code += C_type_result3[right]
    else:
        if "=" in line:
            a, b = line.split("=")
            code += C_type_result1[b]
            code += C_type_result2[a]
            code += "000"

    return code


if __name__ == '__main__':
    main()
