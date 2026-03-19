import java.io.File;
import java.util.Scanner;

public class test {
    public static void main(String[] args) throws Exception {
        // File file = new File("projects/6/Pong/Sys.vm");
        // Scanner sc = new Scanner(file);
        // while (sc.hasNextLine()) {
        //     String str = sc.nextLine();
        //     char [] chs = str.toCharArray();
        //     for (int i = 0; i < chs.length; i++) {
        //         System.out.print((char)chs[i] + "-");
        //     }
        //     System.out.println();
        // }
        // sc.close();
        
        String str = "      ACD";
        System.out.println(str + "--------" + str.length());
        str = str.strip();
        System.out.println(str + "--------" + str.length());
    }
}
