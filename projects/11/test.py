file = open("Main.jack", "r+")
lines = file.readlines()
for line in lines:
    print(line, "--", len(line))
