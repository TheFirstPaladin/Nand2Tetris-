
file1 = open("MyOutput.hack", "r+")
file2 = open("Pong.hack", "r+")
lines1 = file1.readlines()
lines2 = file2.readlines()

cnt = 0
A = []
for i in range(0, 27483):
    if lines1[i] != lines2[i]:
        A.append(i)
print(len(A), "---")
file1.close()
file2.close()