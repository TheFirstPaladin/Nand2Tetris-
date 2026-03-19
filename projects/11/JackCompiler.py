import sys
import re
from typing import List, Tuple, Optional, Dict
import os


#编译器制作还是有点太难了，这里学习一下ai提供的几乎标准的答案（我也没验证过，不知道是不是真厉害）

###########################################################################
# 自定义异常类：增强语法错误信息，包含源代码位置（行号/列号）
###########################################################################
class JackSyntaxError(Exception):
    """
    自定义Jack语法错误异常类
    用于封装语法错误的位置信息和详细描述，方便精准定位错误
    """

    def __init__(self, line_num: int, col_num: int, message: str, source_line: str = ""):
        """
        初始化语法错误异常
        :param line_num: 错误所在行号（从1开始）
        :param col_num: 错误所在列号（从1开始）
        :param message: 错误详细描述
        :param source_line: 错误所在行的源代码
        """
        self.line_num = line_num  # 错误行号
        self.col_num = col_num  # 错误列号
        self.source_line = source_line  # 错误行源代码
        self.message = message  # 错误描述
        super().__init__(self._format_error())

    def _format_error(self) -> str:
        """
        格式化错误信息，生成易读的错误提示
        :return: 格式化后的错误字符串
        """
        # 构建错误提示头部
        error_header = f"❌ Jack语法错误 - 行{self.line_num}, 列{self.col_num}:\n"
        # 显示错误行源代码
        source_line = f"  错误行代码: {self.source_line.strip()}\n" if self.source_line else ""
        # 用^标记错误位置
        marker = " " * (len("  错误行代码: ") + self.col_num - 1) + "^\n" if self.source_line else ""
        # 错误原因
        reason = f"  错误原因: {self.message}"
        return error_header + source_line + marker + reason






























###########################################################################
# 词法分析器类：负责将Jack源代码拆分为Token，并记录每个Token的位置信息
###########################################################################
class JackTokenizer:
    """
    Jack语言词法分析器（Tokenizer）
    核心功能：
    1. 读取Jack源代码，预处理（移除注释、保留行号信息）；
    2. 将源代码拆分为标准化Token（关键字/符号/标识符/整数常量/字符串常量）；
    3. 记录每个Token在源代码中的行号、列号，用于错误定位；
    4. 输出Token列表到T.xml文件（符合《从与非门到俄罗斯方块》规范）。
    """
    # Jack语言关键字集合（所有保留字）
    KEYWORDS = {
        'class', 'constructor', 'function', 'method', 'field', 'static', 'var',
        'int', 'char', 'boolean', 'void', 'true', 'false', 'null', 'this',
        'let', 'do', 'if', 'else', 'while', 'return'
    }

    # Jack语言符号集合（所有特殊符号）
    SYMBOLS = {'{', '}', '(', ')', '[', ']', '.', ',', ';', '+', '-', '*', '/',
               '&', '|', '<', '>', '=', '~'}

    # XML特殊字符转义映射（避免XML解析错误）
    XML_ESCAPE = {'<': '&lt;', '>': '&gt;', '&': '&amp;'}

    def __init__(self, input_path: str):
        """
        初始化词法分析器
        :param input_path: Jack源代码文件路径（.jack后缀）
        """
        # 原始源代码（按行存储，保留行号）：(行号, 行内容)
        #只是单纯的类型注解，告诉我们这个list里的元素会是二元元组，且第一个元素是int型，第二个是字符串str型
        self.raw_source: List[Tuple[int, str]] = []
        # 预处理后的源代码（移除注释，保留行号和列号对应关系）
        self.processed_source: List[Tuple[str, int, int]] = []  # (处理后的文本段, 原始行号, 原始列号)
        # Token列表（包含类型、值、位置信息）
        self.tokens: List[Tuple[str, str, int, int]] = []  # (Token类型, Token值, 行号, 列号)
        # 当前Token指针（用于遍历Token）
        self.current_pos: int = 0

        try:
            # 1. 读取原始源代码（保留行号）, 得到完全的self.raw_source
            self._read_raw_source(input_path)
            # 2. 预处理源代码（移除注释，保留位置信息），得到完全的self.processed_source
            self._preprocess_source()
            # 3. 执行分词，生成Token列表（带位置信息） ,得到完全的self.tokens
            self._tokenize()
        except IndexError as e:
            # 捕获索引越界错误，包装为语法错误
            raise JackSyntaxError(0, 0, f"代码格式异常（可能存在未闭合的字符串/注释）：{str(e)}") from e

    def _read_raw_source(self, input_path: str) -> None:
        """
        读取原始Jack源代码，按行存储，保留行号信息
        :param input_path: 输入文件路径
        :raises FileNotFoundError: 文件不存在时抛出
        """
        try:
            with open(input_path, 'r', encoding='utf-8') as f:
                # 逐行读取，行号从1开始,这里是会保存下来每一行的最后的\n的
                for line_num, line in enumerate(f.readlines(), 1):
                    self.raw_source.append((line_num, line))
        except FileNotFoundError:
            raise JackSyntaxError(0, 0, f"文件不存在：{input_path}")

    def _preprocess_source(self) -> None:
        """
        预处理源代码：
        1. 移除单行注释（//）和多行注释（/* */）；
        2. 保留字符串常量内的注释符号（不处理）；
        3. 记录每个文本段对应的原始行号和列号，用于错误定位。
        """
        # 标记是否处于多行注释中（处理跨行多行注释）
        in_multi_comment = False
        # 遍历每一行原始代码
        for line_num, raw_line in self.raw_source:
            line = raw_line.strip('\n')  # 保留换行符外的所有字符（避免影响列号计算）
            current_col = 1  # 当前列号（从1开始）
            line_len = len(line)  # 当前行长度（避免重复计算）

            # 如果处于多行注释中，先处理多行注释的结束
            if in_multi_comment:
                comment_end = line.find('*/')
                if comment_end != -1:
                    # 找到多行注释结束符，跳过注释部分
                    current_col += comment_end + 2
                    # 截取注释后的内容（避免指针超出范围）
                    line = line[comment_end + 2:] if (comment_end + 2) < line_len else ""
                    line_len = len(line)
                    in_multi_comment = False
                else:
                    # 整行都是多行注释，跳过
                    continue

            # 处理当前行的内容（非多行注释状态）
            while current_col <= line_len:  # 增加边界判断：当前列不超过行长度
                # 1. 处理字符串常量（双引号包裹，内部内容不处理）
                if line[current_col - 1] == '"':
                    # 记录字符串起始位置
                    str_start_col = current_col
                    str_start_idx = current_col - 1  # 字符串起始索引（0-based）
                    # 寻找字符串结束符（从当前位置往后）
                    str_end_idx = line.find('"', current_col)
                    if str_end_idx == -1:
                        # 未找到结束符，抛出错误
                        raise JackSyntaxError(line_num, current_col, "未闭合的字符串常量", raw_line)
                    # 提取字符串内容（保留引号，后续分词时处理）
                    str_segment = line[str_start_idx:str_end_idx + 1]
                    processed_segments = [(str_segment, line_num, str_start_col)]
                    # 更新指针：跳过整个字符串
                    current_col = str_end_idx + 2  # 结束引号的下一列
                    # 直接添加字符串段，跳过后续处理
                    self.processed_source.extend(processed_segments)
                    continue
                # 2. 处理多行注释起始（/*）
                elif current_col + 1 <= line_len and line[current_col - 1:current_col + 1] == '/*':
                    # 寻找多行注释结束符
                    comment_end = line.find('*/', current_col + 1)
                    if comment_end != -1:
                        # 单行内的多行注释，跳过
                        current_col = comment_end + 2
                    else:
                        # 跨行多行注释，标记状态并退出当前行处理
                        in_multi_comment = True
                        break
                # 3. 处理单行注释（//）
                elif current_col + 1 <= line_len and line[current_col - 1:current_col + 1] == '//':
                    # 单行注释，直接退出当前行处理
                    break
                # 4. 普通文本（保留非空白字符）
                else:
                    # 提取连续的普通文本（直到下一个特殊标记）
                    special_positions = []
                    # 查找//的位置
                    slash_pos = line.find('//', current_col - 1)
                    if slash_pos != -1:
                        special_positions.append(slash_pos)
                    # 查找/*的位置
                    multi_comment_pos = line.find('/*', current_col - 1)
                    if multi_comment_pos != -1:
                        special_positions.append(multi_comment_pos)
                    # 查找"的位置
                    quote_pos = line.find('"', current_col - 1)
                    if quote_pos != -1:
                        special_positions.append(quote_pos)

                    # 确定下一个特殊标记的位置
                    if special_positions:
                        next_special = min(special_positions)
                    else:
                        next_special = line_len  # 无特殊标记，取行尾

                    # 提取普通文本段
                    normal_segment = line[current_col - 1:next_special].strip()
                    if normal_segment:  # 只保留非空白内容
                        self.processed_source.append((normal_segment, line_num, current_col))

                    # 更新指针到下一个特殊标记
                    current_col = next_special + 1

    def _tokenize(self) -> None:
        """
        分词核心逻辑：
        将预处理后的文本段拆分为标准化Token，记录每个Token的类型、值和原始位置（行号/列号）。
        Token类型包括：KEYWORD/SYMBOL/IDENTIFIER/INT_CONST/STRING_CONST。
        :raises JackSyntaxError: 遇到无效Token（如超出范围的整数）时抛出。
        """
        # 遍历所有预处理后的文本段
        for seg, base_line, base_col in self.processed_source:
            seg_len = len(seg)
            if seg_len == 0:
                continue  # 跳过空段，避免索引错误
            pos = 0  # 当前段内的偏移量（0-based）

            while pos < seg_len:  # 严格控制pos在段长度范围内
                # 跳过空白字符（但记录列号偏移）
                if seg[pos].isspace():
                    pos += 1
                    continue

                # 1. 匹配符号Token（SYMBOLS集合中的字符）
                if seg[pos] in self.SYMBOLS:
                    token_val = seg[pos]
                    # 记录Token：类型、值、行号、列号（列号=基准列+偏移）
                    self.tokens.append(('SYMBOL', token_val, base_line, base_col + pos))
                    pos += 1
                # 2. 匹配字符串常量（双引号包裹，移除引号存储）
                elif seg[pos] == '"':
                    pos += 1  # 跳过开头引号（pos此时指向字符串内容起始）
                    str_start_pos = pos
                    # 寻找字符串结束符（避免pos超出seg长度）
                    while pos < seg_len and seg[pos] != '"':
                        pos += 1
                    if pos >= seg_len:
                        # 未找到结束符，抛出错误
                        raise JackSyntaxError(base_line, base_col + str_start_pos - 1,
                                              "未闭合的字符串常量", self._get_source_line(base_line))
                    # 提取字符串内容（不含引号）
                    str_val = seg[str_start_pos:pos]
                    self.tokens.append(('STRING_CONST', str_val, base_line, base_col + str_start_pos - 1))
                    pos += 1  # 跳过结尾引号
                # 3. 匹配关键字/标识符/整数常量
                else:
                    # 提取连续的字母/数字/下划线（Jack标识符规则）
                    token_start_pos = pos
                    while pos < seg_len and (seg[pos].isalnum() or seg[pos] == '_'):
                        pos += 1
                    # 截取Token字符串（避免pos超出范围）
                    token_str = seg[token_start_pos:pos]
                    token_col = base_col + token_start_pos  # Token的原始列号

                    # 判断Token类型
                    if token_str in self.KEYWORDS:
                        # 关键字Token
                        self.tokens.append(('KEYWORD', token_str, base_line, token_col))
                    elif token_str.isdigit():
                        # 整数常量：检查范围（0-32767，Jack语言规范）
                        try:
                            int_val = int(token_str)
                            if not (0 <= int_val <= 32767):
                                raise JackSyntaxError(base_line, token_col,
                                                      f"整数常量超出范围（0-32767）：{token_str}",
                                                      self._get_source_line(base_line))
                            self.tokens.append(('INT_CONST', token_str, base_line, token_col))
                        except ValueError:
                            raise JackSyntaxError(base_line, token_col, f"无效整数常量：{token_str}",
                                                  self._get_source_line(base_line))
                    else:
                        # 标识符（变量名/类名/方法名）
                        self.tokens.append(('IDENTIFIER', token_str, base_line, token_col))

    def _get_source_line(self, line_num: int) -> str:
        """
        根据行号获取原始源代码行
        :param line_num: 行号
        :return: 对应行的原始代码字符串
        """
        for l_num, line in self.raw_source:
            if l_num == line_num:
                return line.strip('\n')  # 移除换行符，避免输出混乱
        return ""

    def has_more_tokens(self) -> bool:
        """
        检查是否还有未处理的Token
        :return: True=还有Token，False=已处理完所有Token
        """
        return self.current_pos < len(self.tokens)

    def advance(self) -> None:
        """
        将当前Token指针移动到下一个Token
        仅当has_more_tokens()为True时调用
        """
        if self.has_more_tokens():
            self.current_pos += 1

    def current_token(self) -> Optional[Tuple[str, str, int, int]]:
        """
        获取当前指向的Token（包含位置信息）
        :return: (Token类型, Token值, 行号, 列号)，无Token时返回None
        """
        return self.tokens[self.current_pos] if self.has_more_tokens() else None

    def write_tokens(self, output_path: str) -> None:
        """
        将Token列表输出到T.xml文件（符合书中规范）
        :param output_path: T.xml输出路径
        """
        with open(output_path, 'w', encoding='utf-8') as f:
            # 写入XML头部
            f.write('<tokens>\n')
            self.current_pos = 0  # 重置Token指针到起始位置
            # 遍历所有Token，按格式写入
            while self.has_more_tokens():
                tok_type, tok_val, _, _ = self.current_token()
                # 转义XML特殊字符（仅符号需要）
                if tok_type == 'SYMBOL':
                    tok_val = self.XML_ESCAPE.get(tok_val, tok_val)
                # 写入Token标签（小写类型名）
                f.write(f'  <{tok_type.lower()}>{tok_val}</{tok_type.lower()}>\n')
                self.advance()  # 移动到下一个Token
            # 写入XML尾部
            f.write('</tokens>\n')









































###########################################################################
# 语法分析器类：递归下降解析Token，生成语法分析树XML，支持精准错误定位
###########################################################################
class JackParser:
    """
    Jack语言语法分析器（Parser）
    核心功能：
    1. 基于递归下降算法，解析Tokenizer生成的Token列表；
    2. 严格遵循Jack语言语法规则，构建语法分析树；
    3. 输出语法分析树到XML文件（符合《从与非门到俄罗斯方块》规范）；
    4. 解析过程中捕获语法错误，结合Token位置信息抛出精准的错误提示。
    """

    def __init__(self, tokenizer: JackTokenizer):
        """
        初始化语法分析器
        :param tokenizer: 已完成分词的JackTokenizer实例
        """
        self.tokenizer = tokenizer  # 关联的词法分析器
        self.xml_lines: List[str] = []  # 存储语法分析树XML行
        self.indent: int = 0  # XML缩进级别（控制输出格式）

    def _indent_str(self) -> str:
        """
        生成当前缩进级别对应的空白字符串
        :return: 缩进字符串（每个级别2个空格）
        """
        return '  ' * self.indent

    def _write_xml_start(self, tag: str) -> None:
        """
        写入XML开始标签（不闭合）
        :param tag: XML标签名（如class、letStatement）
        """
        self.xml_lines.append(f'{self._indent_str()}<{tag}>')
        self.indent += 1  # 缩进+1，子标签需要更深的缩进

    def _write_xml_end(self, tag: str) -> None:
        """
        写入XML结束标签
        :param tag: XML标签名（需与_start的tag匹配）
        """
        self.indent -= 1  # 缩进-1，回到父标签级别
        self.xml_lines.append(f'{self._indent_str()}</{tag}>')

    def _write_xml_node(self, tag: str, content: str) -> None:
        """
        写入自闭合的XML节点（包含内容）
        :param tag: XML标签名
        :param content: 标签内的文本内容
        """
        self.xml_lines.append(f'{self._indent_str()}<{tag}>{content}</{tag}>')

    def _eat(self, expected_type: Optional[str] = None, expected_val: Optional[str] = None) -> None:
        """
        消费（匹配并跳过）当前Token，验证其类型/值是否符合预期
        若不匹配则抛出带位置信息的语法错误
        :param expected_type: 期望的Token类型（如KEYWORD/SYMBOL）
        :param expected_val: 期望的Token值（如class/{}）
        :raises JackSyntaxError: Token不匹配或无Token时抛出
        """
        try:
            # 获取当前Token（含位置信息）
            current_token = self.tokenizer.current_token()
            if not current_token:
                # 无Token但期望匹配，抛出错误
                raise JackSyntaxError(0, 0, f"意外的代码结束，期望Token：{expected_val or expected_type}")

            # 解析当前Token信息
            tok_type, tok_val, line_num, col_num = current_token
            # 获取错误行的原始源代码
            source_line = self.tokenizer._get_source_line(line_num)

            # 验证Token类型
            if expected_type and tok_type != expected_type:
                raise JackSyntaxError(
                    line_num, col_num,
                    f"Token类型不匹配：期望{expected_type}，实际{tok_type}（值：{tok_val}）",
                    source_line
                )

            # 验证Token值
            if expected_val and tok_val != expected_val:
                raise JackSyntaxError(
                    line_num, col_num,
                    f"Token值不匹配：期望'{expected_val}'，实际'{tok_val}'",
                    source_line
                )

            # Token匹配成功，写入XML节点
            # 转义XML特殊字符（仅符号需要）
            if tok_type == 'SYMBOL':
                val = self.tokenizer.XML_ESCAPE.get(tok_val, tok_val)
            else:
                val = tok_val
            # 写入Token对应的XML节点
            self._write_xml_node(tok_type.lower(), val)
            # 移动到下一个Token
            self.tokenizer.advance()
        except IndexError as e:
            raise JackSyntaxError(0, 0, f"解析Token时发生异常（可能存在无效字符）：{str(e)}") from e

    # -------------------------- 语法规则解析方法 --------------------------
    def parse_class(self) -> None:
        """
        解析Jack类定义（顶层语法规则）
        语法规则：class → class className { classVarDec* subroutineDec* }
        """
        self._write_xml_start('class')  # 写入class开始标签

        # 匹配关键字class
        self._eat('KEYWORD', 'class')
        # 匹配类名（标识符）
        self._eat('IDENTIFIER')
        # 匹配左大括号{
        self._eat('SYMBOL', '{')

        # 解析类变量声明（static/field，可重复0次或多次）
        while self.tokenizer.has_more_tokens():
            current_tok = self.tokenizer.current_token()
            if current_tok and current_tok[1] in ['static', 'field']:
                self.parse_class_var_dec()
            else:
                break

        # 解析子程序声明（constructor/function/method，可重复0次或多次）
        while self.tokenizer.has_more_tokens():
            current_tok = self.tokenizer.current_token()
            if current_tok and current_tok[1] in ['constructor', 'function', 'method']:
                self.parse_subroutine_dec()
            else:
                break

        # 匹配右大括号}
        self._eat('SYMBOL', '}')

        self._write_xml_end('class')  # 写入class结束标签

    def parse_class_var_dec(self) -> None:
        """
        解析类变量声明
        语法规则：classVarDec → (static | field) type varName (, varName)* ;
        """
        self._write_xml_start('classVarDec')

        # 匹配static或field关键字
        current_tok = self.tokenizer.current_token()
        if current_tok and current_tok[1] in ['static', 'field']:
            self._eat('KEYWORD', current_tok[1])
        else:
            # 抛出错误：期望static/field
            line, col, _ = current_tok[:3] if current_tok else (0, 0, "")
            raise JackSyntaxError(line, col, "期望static或field关键字",
                                  self.tokenizer._get_source_line(line))

        # 匹配类型（int/char/boolean或自定义类名）
        current_tok = self.tokenizer.current_token()
        if current_tok and current_tok[1] in ['int', 'char', 'boolean']:
            self._eat('KEYWORD')  # 基本类型
        elif current_tok and current_tok[0] == 'IDENTIFIER':
            self._eat('IDENTIFIER')  # 自定义类名
        else:
            line, col, _ = current_tok[:3] if current_tok else (0, 0, "")
            raise JackSyntaxError(line, col, "期望类型（int/char/boolean/类名）",
                                  self.tokenizer._get_source_line(line))

        # 匹配第一个变量名
        self._eat('IDENTIFIER')

        # 匹配多个变量名（, varName）
        while self.tokenizer.has_more_tokens():
            current_tok = self.tokenizer.current_token()
            if current_tok and current_tok[1] == ',':
                self._eat('SYMBOL', ',')  # 匹配逗号
                self._eat('IDENTIFIER')  # 匹配后续变量名
            else:
                break

        # 匹配分号
        self._eat('SYMBOL', ';')

        self._write_xml_end('classVarDec')

    def parse_subroutine_dec(self) -> None:
        """
        解析子程序声明（构造函数/函数/方法）
        语法规则：subroutineDec → (constructor | function | method) (void | type) subroutineName ( parameterList ) subroutineBody
        """
        self._write_xml_start('subroutineDec')

        # 匹配子程序类型（constructor/function/method）
        current_tok = self.tokenizer.current_token()
        if current_tok and current_tok[1] in ['constructor', 'function', 'method']:
            self._eat('KEYWORD', current_tok[1])
        else:
            line, col, _ = current_tok[:3] if current_tok else (0, 0, "")
            raise JackSyntaxError(line, col, "期望constructor/function/method关键字",
                                  self.tokenizer._get_source_line(line))

        # 匹配返回类型（void或基本类型/类名）
        current_tok = self.tokenizer.current_token()
        if current_tok and current_tok[1] == 'void':
            self._eat('KEYWORD', 'void')  # void类型
        elif current_tok:
            if current_tok[1] in ['int', 'char', 'boolean']:
                self._eat('KEYWORD')  # 基本类型
            elif current_tok[0] == 'IDENTIFIER':
                self._eat('IDENTIFIER')  # 自定义类名
            else:
                line, col, _ = current_tok[:3]
                raise JackSyntaxError(line, col, "期望返回类型（void/int/char/boolean/类名）",
                                      self.tokenizer._get_source_line(line))

        # 匹配子程序名
        self._eat('IDENTIFIER')

        # 匹配左括号(
        self._eat('SYMBOL', '(')
        # 解析参数列表
        self.parse_parameter_list()
        # 匹配右括号)
        self._eat('SYMBOL', ')')

        # 解析子程序体
        self.parse_subroutine_body()

        self._write_xml_end('subroutineDec')

    def parse_parameter_list(self) -> None:
        """
        解析参数列表
        语法规则：parameterList → ((type varName) (, type varName)*)?
        """
        self._write_xml_start('parameterList')

        # 非空参数列表解析
        if self.tokenizer.has_more_tokens():
            current_tok = self.tokenizer.current_token()
            # 检查是否是参数列表的开始（不是右括号)）
            if current_tok and current_tok[1] != ')':
                # 匹配第一个参数的类型
                if current_tok[1] in ['int', 'char', 'boolean']:
                    self._eat('KEYWORD')
                elif current_tok[0] == 'IDENTIFIER':
                    self._eat('IDENTIFIER')
                else:
                    line, col, _ = current_tok[:3]
                    raise JackSyntaxError(line, col, "期望参数类型（int/char/boolean/类名）",
                                          self.tokenizer._get_source_line(line))
                # 匹配第一个参数名
                self._eat('IDENTIFIER')

                # 匹配后续参数（, type varName）
                while self.tokenizer.has_more_tokens():
                    next_tok = self.tokenizer.current_token()
                    if next_tok and next_tok[1] == ',':
                        self._eat('SYMBOL', ',')  # 匹配逗号
                        # 匹配后续参数的类型
                        type_tok = self.tokenizer.current_token()
                        if type_tok[1] in ['int', 'char', 'boolean']:
                            self._eat('KEYWORD')
                        elif type_tok[0] == 'IDENTIFIER':
                            self._eat('IDENTIFIER')
                        else:
                            line, col, _ = type_tok[:3]
                            raise JackSyntaxError(line, col, "期望参数类型",
                                                  self.tokenizer._get_source_line(line))
                        # 匹配后续参数名
                        self._eat('IDENTIFIER')
                    else:
                        break

        self._write_xml_end('parameterList')

    def parse_subroutine_body(self) -> None:
        """
        解析子程序体
        语法规则：subroutineBody → { varDec* statements }
        """
        self._write_xml_start('subroutineBody')

        # 匹配左大括号{
        self._eat('SYMBOL', '{')

        # 解析局部变量声明（var关键字开头）
        while self.tokenizer.has_more_tokens():
            current_tok = self.tokenizer.current_token()
            if current_tok and current_tok[1] == 'var':
                self.parse_var_dec()
            else:
                break

        # 解析语句块
        self.parse_statements()

        # 匹配右大括号}
        self._eat('SYMBOL', '}')

        self._write_xml_end('subroutineBody')

    def parse_var_dec(self) -> None:
        """
        解析局部变量声明
        语法规则：varDec → var type varName (, varName)* ;
        """
        self._write_xml_start('varDec')

        # 匹配var关键字
        self._eat('KEYWORD', 'var')

        # 匹配变量类型
        current_tok = self.tokenizer.current_token()
        if current_tok and current_tok[1] in ['int', 'char', 'boolean']:
            self._eat('KEYWORD')  # 基本类型
        elif current_tok and current_tok[0] == 'IDENTIFIER':
            self._eat('IDENTIFIER')  # 自定义类名
        else:
            line, col, _ = current_tok[:3] if current_tok else (0, 0, "")
            raise JackSyntaxError(line, col, "期望变量类型（int/char/boolean/类名）",
                                  self.tokenizer._get_source_line(line))

        # 匹配第一个变量名
        self._eat('IDENTIFIER')

        # 匹配多个变量名（, varName）
        while self.tokenizer.has_more_tokens():
            current_tok = self.tokenizer.current_token()
            if current_tok and current_tok[1] == ',':
                self._eat('SYMBOL', ',')
                self._eat('IDENTIFIER')
            else:
                break

        # 匹配分号
        self._eat('SYMBOL', ';')

        self._write_xml_end('varDec')

    def parse_statements(self) -> None:
        """
        解析语句块（多个语句的集合）
        语法规则：statements → letStatement | ifStatement | whileStatement | doStatement | returnStatement*
        """
        self._write_xml_start('statements')

        # 循环解析各类语句
        while self.tokenizer.has_more_tokens():
            current_tok = self.tokenizer.current_token()
            if not current_tok:
                break
            # 根据关键字匹配对应语句
            match current_tok[1]:
                case 'let':
                    self.parse_let()
                case 'if':
                    self.parse_if()
                case 'while':
                    self.parse_while()
                case 'do':
                    self.parse_do()
                case 'return':
                    self.parse_return()
                case _:
                    # 无匹配的语句关键字，退出循环
                    break

        self._write_xml_end('statements')

    def parse_let(self) -> None:
        """
        解析let语句（变量赋值）
        语法规则：letStatement → let varName ([ expression ])? = expression ;
        """
        self._write_xml_start('letStatement')

        # 匹配let关键字
        self._eat('KEYWORD', 'let')
        # 匹配变量名
        self._eat('IDENTIFIER')

        # 可选的数组索引 [expression]
        if self.tokenizer.has_more_tokens():
            current_tok = self.tokenizer.current_token()
            if current_tok and current_tok[1] == '[':
                self._eat('SYMBOL', '[')  # 匹配左中括号
                self.parse_expression()  # 解析索引表达式
                self._eat('SYMBOL', ']')  # 匹配右中括号

        # 匹配等号=
        self._eat('SYMBOL', '=')
        # 解析赋值表达式
        self.parse_expression()
        # 匹配分号
        self._eat('SYMBOL', ';')

        self._write_xml_end('letStatement')

    def parse_if(self) -> None:
        """
        解析if语句（条件分支）
        语法规则：ifStatement → if ( expression ) { statements } (else { statements })?
        """
        self._write_xml_start('ifStatement')

        # 匹配if关键字
        self._eat('KEYWORD', 'if')
        # 匹配左括号(
        self._eat('SYMBOL', '(')
        # 解析条件表达式
        self.parse_expression()
        # 匹配右括号)
        self._eat('SYMBOL', ')')
        # 匹配左大括号{
        self._eat('SYMBOL', '{')
        # 解析if块语句
        self.parse_statements()
        # 匹配右大括号}
        self._eat('SYMBOL', '}')

        # 可选的else分支
        if self.tokenizer.has_more_tokens():
            current_tok = self.tokenizer.current_token()
            if current_tok and current_tok[1] == 'else':
                self._eat('KEYWORD', 'else')  # 匹配else关键字
                self._eat('SYMBOL', '{')  # 匹配左大括号
                self.parse_statements()  # 解析else块语句
                self._eat('SYMBOL', '}')  # 匹配右大括号

        self._write_xml_end('ifStatement')

    def parse_while(self) -> None:
        """
        解析while语句（循环）
        语法规则：whileStatement → while ( expression ) { statements }
        """
        self._write_xml_start('whileStatement')

        # 匹配while关键字
        self._eat('KEYWORD', 'while')
        # 匹配左括号(
        self._eat('SYMBOL', '(')
        # 解析循环条件表达式
        self.parse_expression()
        # 匹配右括号)
        self._eat('SYMBOL', ')')
        # 匹配左大括号{
        self._eat('SYMBOL', '{')
        # 解析循环体语句
        self.parse_statements()
        # 匹配右大括号}
        self._eat('SYMBOL', '}')

        self._write_xml_end('whileStatement')

    def parse_do(self) -> None:
        """
        解析do语句（子程序调用）
        语法规则：doStatement → do subroutineCall ;
        """
        self._write_xml_start('doStatement')

        # 匹配do关键字
        self._eat('KEYWORD', 'do')
        # 解析子程序调用
        self.parse_subroutine_call()
        # 匹配分号
        self._eat('SYMBOL', ';')

        self._write_xml_end('doStatement')

    def parse_return(self) -> None:
        """
        解析return语句（返回值）
        语法规则：returnStatement → return expression? ;
        """
        self._write_xml_start('returnStatement')

        # 匹配return关键字
        self._eat('KEYWORD', 'return')

        # 可选的返回表达式（不是分号则解析表达式）
        if self.tokenizer.has_more_tokens():
            current_tok = self.tokenizer.current_token()
            if current_tok and current_tok[1] != ';':
                self.parse_expression()

        # 匹配分号
        self._eat('SYMBOL', ';')

        self._write_xml_end('returnStatement')

    def parse_expression(self) -> None:
        """
        解析表达式
        语法规则：expression → term (op term)*
        op包括：+ - * / & | < > =
        """
        self._write_xml_start('expression')

        # 解析第一个项
        self.parse_term()

        # 解析后续的op+term组合
        while self.tokenizer.has_more_tokens():
            current_tok = self.tokenizer.current_token()
            if current_tok and current_tok[1] in ['+', '-', '*', '/', '&', '|', '<', '>', '=']:
                self._eat('SYMBOL')  # 匹配运算符
                self.parse_term()  # 解析后续项
            else:
                break

        self._write_xml_end('expression')

    def parse_term(self) -> None:
        """
        解析表达式项（表达式的最小单位）
        语法规则：
        term → intConst | stringConst | keywordConst | varName[expr] | subroutineCall | (expr) | unaryOp term
        unaryOp包括：- ~
        """
        self._write_xml_start('term')

        if not self.tokenizer.has_more_tokens():
            raise JackSyntaxError(0, 0, "表达式项解析时意外结束")

        try:
            # 获取当前Token信息
            current_tok = self.tokenizer.current_token()
            tok_type, tok_val, line_num, col_num = current_tok
            source_line = self.tokenizer._get_source_line(line_num)

            # 匹配整数常量
            if tok_type == 'INT_CONST':
                self._eat('INT_CONST')
            # 匹配字符串常量
            elif tok_type == 'STRING_CONST':
                self._eat('STRING_CONST')
            # 匹配关键字常量（true/false/null/this）
            elif tok_type == 'KEYWORD' and tok_val in ['true', 'false', 'null', 'this']:
                self._eat('KEYWORD')
            # 匹配括号表达式 (expression)
            elif tok_val == '(':
                self._eat('SYMBOL', '(')  # 匹配左括号
                self.parse_expression()  # 解析内部表达式
                self._eat('SYMBOL', ')')  # 匹配右括号
            # 匹配一元运算符（- ~）+ term
            elif tok_val in ['-', '~']:
                self._eat('SYMBOL')  # 匹配一元运算符
                self.parse_term()  # 解析后续项
            # 匹配变量/数组/子程序调用
            elif tok_type == 'IDENTIFIER':
                self._eat('IDENTIFIER')  # 匹配变量名/类名/子程序名

                # 检查后续Token，判断是数组/子程序调用
                if self.tokenizer.has_more_tokens():
                    next_tok = self.tokenizer.current_token()
                    if next_tok:
                        next_val = next_tok[1]
                        # 数组访问：varName[expression]
                        if next_val == '[':
                            self._eat('SYMBOL', '[')
                            self.parse_expression()
                            self._eat('SYMBOL', ']')
                        # 子程序直接调用：subroutineName(expressionList)
                        elif next_val == '(':
                            self._eat('SYMBOL', '(')
                            self.parse_expression_list()
                            self._eat('SYMBOL', ')')
                        # 类/对象调用：className.subroutineName(expressionList)
                        elif next_val == '.':
                            self._eat('SYMBOL', '.')
                            self._eat('IDENTIFIER')  # 匹配方法名
                            self._eat('SYMBOL', '(')
                            self.parse_expression_list()
                            self._eat('SYMBOL', ')')
            # 无效的表达式项
            else:
                raise JackSyntaxError(line_num, col_num, f"无效的表达式项：{tok_val}", source_line)
        except IndexError as e:
            raise JackSyntaxError(0, 0, f"解析表达式项时发生异常：{str(e)}") from e

        self._write_xml_end('term')

    def parse_subroutine_call(self) -> None:
        """
        解析子程序调用
        语法规则：subroutineCall → subroutineName(expressionList) | (className | varName).subroutineName(expressionList)
        """
        # 匹配第一个标识符（子程序名/类名/对象名）
        self._eat('IDENTIFIER')

        # 检查是否是类/对象调用（.methodName）
        if self.tokenizer.has_more_tokens():
            next_tok = self.tokenizer.current_token()
            if next_tok and next_tok[1] == '.':
                self._eat('SYMBOL', '.')  # 匹配点号
                self._eat('IDENTIFIER')  # 匹配方法名

        # 匹配左括号(
        self._eat('SYMBOL', '(')
        # 解析参数表达式列表
        self.parse_expression_list()
        # 匹配右括号)
        self._eat('SYMBOL', ')')

    def parse_expression_list(self) -> None:
        """
        解析表达式列表（子程序调用参数）
        语法规则：expressionList → (expression (, expression)*)?
        """
        self._write_xml_start('expressionList')

        # 非空表达式列表
        if self.tokenizer.has_more_tokens():
            current_tok = self.tokenizer.current_token()
            if current_tok and current_tok[1] != ')':
                # 解析第一个表达式
                self.parse_expression()
                # 解析后续表达式（, expression）
                while self.tokenizer.has_more_tokens():
                    next_tok = self.tokenizer.current_token()
                    if next_tok and next_tok[1] == ',':
                        self._eat('SYMBOL', ',')
                        self.parse_expression()
                    else:
                        break

        self._write_xml_end('expressionList')

    def parse(self) -> None:
        """
        语法分析主入口：从class规则开始解析整个Token列表
        :raises JackSyntaxError: 解析过程中发现语法错误时抛出
        """
        try:
            # 重置Token指针到起始位置
            self.tokenizer.current_pos = 0
            # 从顶层class规则开始解析
            self.parse_class()
            # 检查是否有未解析的Token（语法不完整）
            if self.tokenizer.has_more_tokens():
                remaining_tok = self.tokenizer.current_token()
                line, col, _ = remaining_tok[:3]
                raise JackSyntaxError(
                    line, col,
                    f"解析完成后仍有未处理的Token：{remaining_tok[1]}（类型：{remaining_tok[0]}）",
                    self.tokenizer._get_source_line(line)
                )
        except IndexError as e:
            raise JackSyntaxError(0, 0, f"语法解析异常：{str(e)}") from e

    def write_xml(self, output_path: str) -> None:
        """
        将语法分析树写入XML文件
        :param output_path: 输出文件路径
        """
        with open(output_path, 'w', encoding='utf-8') as f:
            # 将XML行列表拼接为字符串并写入
            f.write('\n'.join(self.xml_lines))































###########################################################################
# 主函数：处理命令行参数，执行编译流程，捕获并输出错误
###########################################################################
def main(input_path) -> None:
    """
    Jack编译器主入口函数：
    1. 解析命令行参数，验证输入文件；
    2. 执行词法分析（生成T.xml）；
    3. 执行语法分析（生成语法分析树XML）；
    4. 捕获所有错误，输出格式化的错误提示。
    """
    # 1. 验证命令行参数
    #     if len(sys.argv) != 2:
    #     print("📚 使用方法：python jack_compiler.py <输入文件.jack>")
    #     print("   示例：python jack_compiler.py Test.jack")
    #     sys.exit(1)
    #
    # # 2. 获取输入输出路径
    # input_path = sys.argv[1]
    # 验证输入文件后缀
    if not input_path.endswith('.jack'):
        print(f"❌ 错误：输入文件必须是.jack后缀（当前文件：{input_path}）")
        sys.exit(1)
    # 生成输出路径（替换.jack为T.xml和.xml）
    base_path = input_path[:-5]  # 移除.jack后缀
    t_xml_path = f'{base_path}T.xml'  # 词法分析输出
    final_xml_path = f'{base_path}.xml'  # 语法分析树输出

    try:
        # 3. 执行词法分析
        print(f"🔍 开始词法分析：{input_path}")
        #生成词法分析类的对象，来调用词法分析的功能并保存最终结果
        tokenizer = JackTokenizer(input_path)
        # 输出Token到T.xml
        tokenizer.write_tokens(t_xml_path)
        print(f"✅ 词法分析完成，输出：{t_xml_path}")

        # 4. 执行语法分析
        print(f"🔍 开始语法分析：{input_path}")
        parser = JackParser(tokenizer)
        parser.parse()
        # 输出语法分析树到XML
        parser.write_xml(final_xml_path)
        print(f"✅ 语法分析完成，输出：{final_xml_path}")

        # 5. 编译完成提示
        print("\n🎉 Jack编译完成！生成文件：")
        print(f"   - 词法分析结果：{t_xml_path}")
        print(f"   - 语法分析树：{final_xml_path}")

    # 捕获自定义Jack语法错误
    except JackSyntaxError as e:
        print(f"\n{e}")  # 输出格式化的错误信息
        sys.exit(1)
    # 捕获其他异常（如文件读写错误）
    except Exception as e:
        print(f"\n❌ 编译过程中发生未预期错误：{str(e)}")
        # 打印异常堆栈（便于调试）
        import traceback
        traceback.print_exc()
        sys.exit(1)


# 程序入口
if __name__ == '__main__':
    dirPath = "projects/11/"
    #这样就可以实现对该文件夹下面的全部的文件的处理了
    if os.path.isdir(dirPath):
        print("输入路径它不是一个文件夹,乱搞")
        sys.exit(1)
    with os.scandir(dirPath) as files:
        for file in files:
            if file.name.endswith(".jack"):
                main(file.name)


    




"""
在下面，就简单总结一下代码的逻辑吧
先说代码结构，一共是这么几个存在：
1.JackSyntaxError语法错误信息类，主要用于输出错误信息
2.JackTokenizer词法分析类,主要用于词法分析
3.JackParser语法分析类，用于语法分析生成语法分析树
4.主函数main，然后是程序入口if……
整个的执行过程：
1.词法分析，将原来的jack文件，全部都解析为字节序列，结果打印在xxxT.xml里面
2.语法分析，则是借助词法分析器的分析结果，生成语法分析树，也就是xxx.xml里面
对于词法分析：
呃，对词法分析没啥好说的，我觉得这个词法分析使用C语言或者java都比python要好
反正关键的数据结构，是一个token对象数组tokens，其中每一个对象token都应该是一个四元组/三元组
这四个属性分别为：token的类型（字符串表述），token的值（字符串表述），token的起始行号（和列号）没列号的话就是三元组
我们的词法分析的目的，不过就是生成这个token字符序列罢了
我反正是觉着词法分析真心不难，不是以一行一行为元素遍历，
而是整个文件的初始字符都放置在一起，并且使用一大一小两个状态机嵌套。
第一个状态机负责定义单个token的边界，第二个则是判断字符是否合法。
至于语法分析，其实完全类似那个递归下降文法的那个文法的写法，输入为字符序列，输出为语法分析树
"""

