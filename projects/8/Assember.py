import sys
import os

class VMCompiler:
    def __init__(self, input_file, output_file):
        # 输入/输出文件路径
        self.input_file = input_file
        self.output_file = output_file
        # 存储预处理后的VM指令（去注释、空行）
        self.vm_instructions = []
        # 生成唯一返回地址的计数器（处理call指令时用）
        #具体来说这个变量其实只是单纯地让汇编代码的标签形成唯一性罢了
        self.return_count = 0
        # 静态变量基地址（Nand2Tetris规定static从RAM16开始）
        self.static_base = 16
        # 临时存储区基地址（temp从RAM5开始）
        self.temp_base = 5
        # 预定义段映射：VM段 → Hack汇编中的符号/基地址
        self.segment_map = {
            "local": "LCL",       # local → LCL寄存器
            "argument": "ARG",    # argument → ARG寄存器
            "this": "THIS",       # this → THIS寄存器
            "that": "THAT",       # that → THAT寄存器
            "pointer0": "THIS",   # pointer 0 → THIS寄存器
            "pointer1": "THAT",   # pointer 1 → THAT寄存器
            "temp": str(self.temp_base),  # temp → RAM5开始
            "static": str(self.static_base) # static → RAM16开始
        }
        # 算术/逻辑指令映射：VM指令 → Hack汇编代码片段
        self.arithmetic_ops = {
            "add": ["@SP", "M=M-1", "A=M", "D=M", "@SP", "M=M-1", "A=M", "M=M+D", "@SP", "M=M+1"],
            "sub": ["@SP", "M=M-1", "A=M", "D=M", "@SP", "M=M-1", "A=M", "M=M-D", "@SP", "M=M+1"],
            "neg": ["@SP", "M=M-1", "A=M", "M=-M", "@SP", "M=M+1"],
            "eq": self._gen_compare_op("JEQ"),  # 等于判断
            "gt": self._gen_compare_op("JGT"),  # 大于判断
            "lt": self._gen_compare_op("JLT"),  # 小于判断
            "and": ["@SP", "M=M-1", "A=M", "D=M", "@SP", "M=M-1", "A=M", "M=M&D", "@SP", "M=M+1"],
            "or": ["@SP", "M=M-1", "A=M", "D=M", "@SP", "M=M-1", "A=M", "M=M|D", "@SP", "M=M+1"],
            "not": ["@SP", "M=M-1", "A=M", "M=!M", "@SP", "M=M+1"]
        }

    def _gen_compare_op(self, jump_op):
        """辅助函数：生成比较指令（eq/gt/lt）的汇编代码（Hack平台无直接比较指令，需手动实现）"""
        #生成跳转标签，通过return_count += 1来保证这些标签不会发生较大规模的转变
        label = f"COMPARE_{jump_op}_{self.return_count}"
        self.return_count += 1
        return [
            "@SP", "M=M-1", "A=M", "D=M",  # 弹出第二个操作数到D
            "@SP", "M=M-1", "A=M", "D=M-D", # 弹出第一个操作数，计算差值到D
            f"@{label}", f"D;{jump_op}",    # 满足条件跳转到标签
            "@SP", "A=M", "M=0",            # 不满足则栈顶设为0（false）
            "@SP", "M=M+1", f"@END_{label}", "0;JMP",
            f"({label})", "@SP", "A=M", "M=-1", # 满足则栈顶设为-1（true）
            "@SP", "M=M+1", f"(END_{label})"
        ]

    def read_vm_file(self):
        """读取VM文件，预处理：去除注释、空行，拆分指令"""
        with open(self.input_file, 'r', encoding='utf-8') as f:
            for line_num, line in enumerate(f, 1):
                # 去除行尾换行符，拆分注释（//后的内容丢弃）
                clean_line = line.strip().split("//")[0].strip()
                # 跳过空行和纯注释行
                if not clean_line:
                    continue
                # 拆分指令（按空格分割，比如"push local 0" → ["push", "local", "0"]）
                parts = clean_line.split()
                #得到了所有的VM代码，都存放在self.vm_instruction里面去了
                self.vm_instructions.append((parts, line_num))  # 保存指令+行号（便于调试）

    def get_segment_address(self, segment, index):
        """核心方法：根据VM段和偏移量，生成对应的Hack地址汇编代码"""
        if segment == "constant":
            # constant段直接返回数值（无地址，仅常量）
            return [f"@{index}"]
        elif segment in ["local", "argument", "this", "that"]:
            # 基于寄存器的段：地址 = 寄存器值 + 偏移量
            reg = self.segment_map[segment]
            return [f"@{reg}", "D=M", f"@{index}", "A=D+A"]
        elif segment == "pointer":
            # pointer 0→THIS，pointer1→THAT（无偏移，index只能是0/1）
            reg = self.segment_map[f"pointer{index}"]
            return [f"@{reg}", "A=M"]
        elif segment == "temp":
            # temp段：地址 = temp_base + index（RAM5+index）
            addr = self.temp_base + int(index)
            return [f"@{addr}"]
        elif segment == "static":
            # static段：地址 = static_base + index（RAM16+index）
            # 附加文件名前缀，避免不同文件static变量冲突
            filename = os.path.basename(self.input_file).split(".")[0]
            addr = self.static_base + int(index)
            return [f"@{filename}.static{index}"]  # 比如Main.static0 → RAM16
        else:
            raise ValueError(f"未知的内存段：{segment}（行号：line_num）")

    def handle_push(self, parts, line_num):
        """处理push指令：push [段] [偏移量]"""
        _, segment, index = parts
        # 1. 获取目标地址的汇编代码
        addr_code = self.get_segment_address(segment, index)
        # 2. 生成push的汇编：读取地址值 → 压入栈
        push_code = []
        if segment == "constant":
            # constant段：直接把常量压栈
            push_code = addr_code + ["D=A", "@SP", "A=M", "M=D", "@SP", "M=M+1"]
        else:
            # 其他段：先读取地址对应的值，再压栈
            push_code = addr_code + ["D=M", "@SP", "A=M", "M=D", "@SP", "M=M+1"]
        return push_code

    def handle_pop(self, parts, line_num):
        """处理pop指令：pop [段] [偏移量]"""
        _, segment, index = parts
        # 1. 获取目标地址的汇编代码
        addr_code = self.get_segment_address(segment, index)
        # 2. 生成pop的汇编：弹出栈顶值 → 写入目标地址
        # 注意：Hack汇编不能直接写内存，需先把地址存到R13临时寄存器
        pop_code = [
            "@SP", "M=M-1", "A=M", "D=M",  # 弹出栈顶值到D
            "@R13", "M=D"                  # 暂存到R13
        ] + addr_code + [                  # 计算目标地址
            "D=A", "@R14", "M=D",          # 目标地址存到R14
            "@R13", "D=M", "@R14", "A=M", "M=D"  # 把R13的值写入目标地址
        ]
        return pop_code

    def handle_function(self, parts, line_num):
        """处理function指令：function [函数名] [局部变量数]"""
        _, func_name, local_count = parts
        func_code = [f"({func_name})"]  # 生成函数入口标签
        # 初始化局部变量（push 0，执行local_count次）
        for _ in range(int(local_count)):
            func_code += ["@0", "D=A", "@SP", "A=M", "M=D", "@SP", "M=M+1"]
        return func_code

    def handle_call(self, parts, line_num):
        """处理call指令：call [函数名] [参数数] → 严格遵循Nand2Tetris伪代码"""
        _, func_name, arg_count = parts
        return_label = f"RET_{func_name}_{self.return_count}"
        self.return_count += 1
        call_code = [
            # 1. 压入返回地址
            f"@{return_label}", "D=A", "@SP", "A=M", "M=D", "@SP", "M=M+1",
            # 2. 保存调用方的LCL/ARG/THIS/THAT寄存器
            "@LCL", "D=M", "@SP", "A=M", "M=D", "@SP", "M=M+1",
            "@ARG", "D=M", "@SP", "A=M", "M=D", "@SP", "M=M+1",
            "@THIS", "D=M", "@SP", "A=M", "M=D", "@SP", "M=M+1",
            "@THAT", "D=M", "@SP", "A=M", "M=D", "@SP", "M=M+1",
            # 3. 重置ARG = SP - arg_count -5
            "@SP", "D=M", f"@{arg_count}", "D=D-A", "@5", "D=D-A", "@ARG", "M=D",
            # 4. 重置LCL = SP
            "@SP", "D=M", "@LCL", "M=D",
            # 5. 跳转到被调用函数
            f"@{func_name}", "0;JMP",
            # 6. 生成返回地址标签
            #1和6的配合从而实现最终返回到这个位置里来
            f"({return_label})"
        ]
        return call_code

    def handle_return(self, parts, line_num):
        """处理return指令 → 严格遵循Nand2Tetris伪代码"""
        return_code = [
            # 1. FRAME = LCL（暂存到R13）
            "@LCL", "D=M", "@R13", "M=D",
            # 2. RET = FRAME -5（返回地址暂存到R14）
            "@5", "A=D-A", "D=M", "@R14", "M=D",
            # 3. *ARG = pop()（返回值写入ARG段）
            "@SP", "M=M-1", "A=M", "D=M", "@ARG", "A=M", "M=D",
            # 4. SP = ARG +1
            "@ARG", "D=M", "@1", "D=D+A", "@SP", "M=D",
            # 5. 恢复THAT = FRAME-1
            "@R13", "D=M", "@1", "A=D-A", "D=M", "@THAT", "M=D",
            # 6. 恢复THIS = FRAME-2
            "@R13", "D=M", "@2", "A=D-A", "D=M", "@THIS", "M=D",
            # 7. 恢复ARG = FRAME-3
            "@R13", "D=M", "@3", "A=D-A", "D=M", "@ARG", "M=D",
            # 8. 恢复LCL = FRAME-4
            "@R13", "D=M", "@4", "A=D-A", "D=M", "@LCL", "M=D",
            # 9. 跳转到返回地址
            #这里是直接跳跃，我还以为是push和pop这个值，我C我真有点没学好，对这VM代码和汇编代码看懵了
            "@R14", "A=M", "0;JMP"
        ]
        return return_code

    # ===================== 新增：处理label指令 =====================
    def handle_label(self, parts, line_num):
        """处理label指令：label [标签名]"""
        _, label_name = parts
        # Hack汇编中标签的格式是 (标签名)，直接生成即可
        return [f"({label_name})"]

    # ===================== 新增：处理goto指令 =====================
    def handle_goto(self, parts, line_num):
        """处理goto指令：goto [标签名] → 无条件跳转到指定标签"""
        _, label_name = parts
        # 汇编逻辑：@标签名 → 选中标签地址 → 0;JMP（无条件跳转）
        return [f"@{label_name}", "0;JMP"]

    # ===================== 新增：处理if-goto指令 =====================
    def handle_if_goto(self, parts, line_num):
        """处理if-goto指令：if-goto [标签名] → 栈顶值非0时跳转到指定标签"""
        _, label_name = parts
        # 汇编逻辑：
        # 1. 弹出栈顶值到D寄存器
        # 2. @标签名 → D;JNE（D≠0时跳转，对应VM的“非0则跳转”逻辑）
        return [
            "@SP", "M=M-1", "A=M", "D=M",  # 弹出栈顶值到D
            f"@{label_name}", "D;JNE"      # 非0则跳转到标签
        ]

    def handle_instruction(self, parts, line_num):
        """分发处理单条VM指令"""
        opcode = parts[0]
        if opcode == "push":
            return self.handle_push(parts, line_num)
        elif opcode == "pop":
            return self.handle_pop(parts, line_num)
        elif opcode == "function":
            return self.handle_function(parts, line_num)
        elif opcode == "call":
            return self.handle_call(parts, line_num)
        elif opcode == "return":
            return self.handle_return(parts, line_num)
        # ===================== 新增：label/goto/if-goto分发 =====================
        elif opcode == "label":
            return self.handle_label(parts, line_num)
        elif opcode == "goto":
            return self.handle_goto(parts, line_num)
        elif opcode == "if-goto":
            return self.handle_if_goto(parts, line_num)
        # ======================================================================
        elif opcode in self.arithmetic_ops:
            # 算术/逻辑指令直接返回预定义汇编
            return self.arithmetic_ops[opcode]
        else:
            raise ValueError(f"不支持的VM指令：{opcode}（行号：{line_num}）")

    def generate_assembly(self):
        """生成最终的Hack汇编代码（包含初始化代码）"""
        # 汇编头部：初始化SP指针（Hack平台SP初始指向RAM256）
        #下面的玩意将会收集所有的最终生成的汇编代码
        # assembly = [
        #     "@256", "D=A", "@SP", "M=D",  # SP = 256
        #     "@Sys.init", "0;JMP"           # 跳转到Sys.init（程序入口）
        # ]
        assembly = []   #不知道不添加这玩意，之后会是什么情况
        # 处理每条VM指令
        for parts, line_num in self.vm_instructions:
            #在这里处理每一行的数据
            try:
                #这里instr_assembly就是对应的生成的汇编代码
                instr_assembly = self.handle_instruction(parts, line_num)
                assembly.extend(instr_assembly)
            except Exception as e:
                print(f"处理指令失败（行{line_num}）：{parts} → {e}")
                sys.exit(1)
        # 写入输出文件
        with open(self.output_file, 'w', encoding='utf-8') as f:
            f.write("\n".join(assembly))
        print(f"编译完成！汇编文件已保存到：{self.output_file}!")

    def compile(self):
        """编译主流程：读取→预处理→生成汇编"""
        self.read_vm_file()
        self.generate_assembly()

def main():
    """主函数：接收命令行参数（输入VM文件路径，输出汇编文件路径）"""
    # if len(sys.argv) != 3:
    #     print("用法：python vm_compiler.py [输入VM文件路径] [输出汇编文件路径]")
    #     sys.exit(1)
    # input_file = sys.argv[1]
    # output_file = sys.argv[2]
    input_file = "test.vm"
    output_file = "test.asm"
    # 初始化编译器并编译
    compiler = VMCompiler(input_file, output_file)
    compiler.compile()

if __name__ == "__main__":
    main()