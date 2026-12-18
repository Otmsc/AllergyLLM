import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
public class HashPwd {
  public static void main(String[] a) {
    System.out.println(new BCryptPasswordEncoder().encode(a.length > 0 ? a[0] : "123456"));
  }
}
