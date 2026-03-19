(Loop)
    @KBD
	D = M
	@CLEAR
	D; JEQ
	@FILL
	0; JMP

(CLEAR)
    @color
	M = 0
	@DRAW
	0; JMP

(FILL)
    @color
	M = -1
	@DRAW
	0; JMP

(DRAW)
    @SCREEN
	D = A
	@addr
	M = D

(DRAW_Loop)
    @KBD
	D = A
    @addr
    D = D - M
    @Loop
    D; JLE
	@color
	D = M
    @addr
    A = M
    M = D
    @addr
    M = M + 1
    @DRAW_Loop
    0; JMP	