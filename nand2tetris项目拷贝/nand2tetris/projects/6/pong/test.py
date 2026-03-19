FigureTable = {}
figureNum = 0
A_state_mechine = {'As0':['As1', 'As2', 'As1', 'Asx'], 'As1':['As1', 'Asx', 'Asx', 'Asx'],
                   'As2':['As2', 'As2', 'Asx', 'Asx']}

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
        if (Astate == 'As2' or Astate == "As1")and line not in FigureTable:
            FigureTable[line] = figureNum + 1024
            figureNum += 1
            return 1, line.replace(" ", "")
        else:
            return 1, line.replace(" ", "")


    #判断此时是否是标签伪指令
    if x[2] == 1:
        if not line.endswith(')'):
            return 0, line
        line_content = line[1:-1]
        xnt = 0
        isLegal = True
        for i in line_content:
            if xnt == 0:
                if not (i.isalpha() or i in "_:.$"):
                    return 0, line_content
                xnt += 1
            if not (i.isalnum() or i in "_:.$"):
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

if __name__ == '__main__':
    file1 = open('output.txt', 'r')
    file2 = open('Pong.hack', 'r')
    cnt = 0
    lines1 = file1.readlines()
    lines2 = file2.readlines()
    num = 0
    for line1 in lines1:
        line2 = lines2[cnt]
        if not cnt == len(lines1) - 1:
            line1 = line1[:-1]
            line2 = line2[:-1]
        cnt += 1
        if line1 != line2:
            print(line1, "--", line2, "-", cnt, end="\n")
            num += 1
    print(num)



