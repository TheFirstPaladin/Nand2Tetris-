TempJumpNum = 0  #处理eq，lt，gt这些东西的时候，需要好多好多东西啊
cnt = 0
MemoryAccess_Type = ["pop", "push"]
StackArithmetic_Type = ["add", "sub", "neg", "eq", "gt", "lt", "and", "or", "not"]
commandType = {"add":"C_ARITHMETIC", "sub":"C_ARITHMETIC", "neg":"C_ARITHMETIC",
               "eq":"C_ARITHMETIC", "gt":"C_ARITHMETIC", "lt":"C_ARITHMETIC", "and":"C_ARITHMETIC",
               "or":"C_ARITHMETIC", "not":"C_ARITHMETIC", "push":"C_PUSH", "pop":"C_POP"}
Arithmetic_0 = {"add":"+", "sub":"-", "and":"&", "or":"|"}
Arithmetic_1 = {"eq":"JEQ", "gt":"JGT", "lt":"JLT"}
Arithmetic_2 = {"neg":"-", "not":"!"}
# 段（segment）→ 对应的寄存器/基地址标识
segment_to_register = {
    "local": "LCL",       # local段 → LCL寄存器（基地址）
    "argument": "ARG",    # argument段 → ARG寄存器（基地址）
    "this": "THIS",       # this段 → THIS寄存器（基地址）
    "that": "THAT",       # that段 → THAT寄存器（基地址）
    "temp": 5,            # temp段基地址固定为RAM地址5（范围5-12）
    "pointer": 3
}
filename = ""
#驱动函数，一条条代码来进行处理
def main():
    global filename
    global cnt
    file = open("MemoryAccess\\BasicTest\\BasicTest.VM", "r+")
    openfile = open("MemoryAccess\\BasicTest\\BasicTest.asm", "w+")
    filename = "BasicTest"
    lines = file.readlines()
    for line in lines:
        line_copy = line
        line = line.strip()
        if line.startswith("//") or line == "":
            cnt += 1
            continue
        #这是最后一行，没有\n就多加一个
        if not line.endswith("\n"):
            line = line + "\n"
        #去掉最后面的回车
        line = line[:-1]
        if "//" in line:
            line, comment = line.split("//", 1)
        #去掉两边的空格
        line = line.strip()

        # 接下来才是开始干正事
        #对其进行符号解析，得到解析的结果
        command, arg1, arg2 = Prase(line)
        if command in MemoryAccess_Type:
            code = MemoryAccess_func(command, arg1, arg2, line_copy)
            openfile.write(code)
        elif command in StackArithmetic_Type:
            code = StackArithmetic_func(command, line_copy)
            openfile.write(code)
        else:
            pass
        cnt += 1

def Prase(line):
    cnt = 0
    for char in line:
        if char == " ":
            cnt += 1
    #只有一个commandType， 直接明白地处理
    if cnt == 0:
        return line, 0, 0
    #有两个参数（暂时不考虑有一个参数的情况）
    if cnt == 2:
        command, arg1, arg2 = line.split(" ")
        return command, arg1, arg2
    return line, 0, 0



def MemoryAccess_func(commandType, arg1, arg2, line):
    _filename = filename
    code = "//" + line + "\n"
    if commandType == "push":
        #如果在这里面，说明arg1不是constant和static
        if arg1 in segment_to_register:
            char = segment_to_register[arg1]
            if type(char) == str:  #对应前4个部分
                code += f"@{str(arg2)}\nD=A\n@{char}\n@A=M\nA=D+A\nD=M\n@SP\n"
                code += f"A=M\nM=D\n@SP\nM=M+1\n"
            else:    #对应着temp和pointer
                char = str(segment_to_register[arg1] + arg2)
                code += f"@{char}\nD=M\n@SP\nA=M\nM=D\n@SP\nM=M+1\n"
        else:   #此时对应着constant或static
            if arg1 == "constant":
                char = str(arg2)
                code += f"@{char}\nD=A\n@SP\nA=M\nM=D\n@SP\nM=M+1\n"
            elif arg1 == "static":
                char = _filename + "." + str(arg2)
                code += f"@{char}\nD=M\n@SP\nA=M\nM=D\n@SP\nM=M+1\n"
    else:   #对应这pop
         #如果在这里，说明arg1不是constant和static
        if arg1 in segment_to_register:
            char = segment_to_register[arg1]
            if type(char) == str:  #对应前4个部分
                code += f"@{char}\nD=M\n@{str(arg2)}\nA=D+A\nD=A\n"
                code += f"@R13\nM=D\n@SP\nM=M-1\nA=M\nD=M\n@R13\nA=M\nM=D\n"
            else:   #对应temp和pointer这两个部分
                char = str(segment_to_register[arg1] + arg2)
                code += f"@{char}\nD=A\n@R13\nM=D\n@SP\nM=M-1\nA=M\nD=M\n@R13\nA=M\nM=D\n"
        else:
           #此时是没有constant的
            if arg1 == "static":
                char = _filename + "." + str(arg2)
                code += f"@{char}\nD=A\n@R13\nM=D\n@SP\nM=M-1\nA=M\nD=M\n@R13\nA=M\nM=D\n"
    return code

def StackArithmetic_func(commandType, line): 
    global TempJumpNum
    code = ""
    if commandType in Arithmetic_0:
        char = Arithmetic_0[commandType]
        code += "//" + line + "\n"
        code += f"@SP\nA=M\nA=A-1\nM=M{char}D\n@SP\nM=M-1\n"
        return code
    elif commandType in Arithmetic_1:
        char = Arithmetic_1[commandType]
        code += "//" + line + "\n"
        code += f"@SP\nM=M-1\nA=M\nD=M\nA=A-1\nD=M-D\n@True_{str(TempJumpNum)}\n"
        code += f"D;{char}\n@SP\nA=A-1\nA=M\nM=0\n@False_{str(TempJumpNum)}\n0;JMP\n"
        code += f"(True_{str(TempJumpNum)})\n@SP\n(False_{str(TempJumpNum)})\n"
        TempJumpNum += 1
        code += "A=A-1\nA=M\nM=-1\n"
    elif commandType in Arithmetic_2:
        char = Arithmetic_2[commandType]
        code += "//" + line + "\n"
        code += f"@SP\nA=M\nA=A-1\nM={char}M\n"
    return code


if __name__ == "__main__":
    main()