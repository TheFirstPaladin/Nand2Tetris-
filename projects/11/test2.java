public class test2 {
    public static int[] getAverages(int[] nums, int k) {
        int n = nums.length;
        int [] ans = new int[n];
        int sum = 0;
        for (int i = 0; i < n; i++) {
            if (i <= 2 * k) {
                sum += nums[i];
                if (i <= k - 1) {
                    ans[i] = -1;
                }
            }
            if (i == 2 * k) {
                ans[i - k] = sum / (2 * k + 1);
            }
            if (i > 2 * k) {
                sum = nums[i] - nums[i - 2 * k - 1] + sum;
                ans[i - k] = sum / (2 * k + 1);
                if (i >= n - k - 1) {
                    ans[i] = -1;
                }
            } 
        }
        return ans;
    }

    public static void main(String [] args) {
        int [] nums = {7,4,3,9,1,8,5,2,6};
        int [] ans = getAverages(nums, 3);
        for (int i = 0; i < ans.length; i++) {
            System.out.print(ans[i] + ", ");
        }
    }

}
