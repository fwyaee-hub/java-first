# Java 项目面试高分话术脚本 (Project Interview Script)

这份文档专门为你准备，用于应对面试中常见的八股文提问。
**核心策略**：不要只背理论，必须强行关联到你的代码实现上，证明你有实战经验。

---

## 1. 基础篇：String 与 StringBuilder 的区别

**面试官问**：
> "String, StringBuilder, StringBuffer 有什么区别？"

**你的高分回答（直接背诵）**：
> "String 是不可变的 (Immutable)，每次修改字符串都会创建新的对象，如果频繁修改会产生大量内存垃圾。
>
> 在我的项目中，我特别注意了这一点。比如在 **`FileController`** 计算文件哈希值的时候，因为需要在一个循环里把字节数组拼成 16 进制字符串，我使用了 **`StringBuilder`**。
>
> 代码位置在 **`FileController.java` 第 194 行**。如果在那里直接用 String 相加，每循环一次就会 new 一个新 String，文件一大内存就爆了。用 StringBuilder 就可以在原对象上修改，性能好很多。
>
> 至于 StringBuffer，它是线程安全的，但因为我那个变量是方法内部的局部变量，不涉及多线程共享，所以用轻量级的 StringBuilder 就够了。"

**代码证据**：
> [FileController.java:L194-L197](src/main/java/com/example/firstjava/controller/FileController.java#L194-L197)
> ```java
> StringBuilder sb = new StringBuilder();
> for (byte b : java.security.MessageDigest.getInstance("SHA-256").digest(encryptedContent)) {
>     sb.append(String.format("%02x", b));
> }
> ```

---

## 2. 框架篇：IOC (控制反转) 与 DI (依赖注入)

**面试官问**：
> "谈谈你对 Spring IOC 和 DI 的理解？"

**你的高分回答（直接背诵）**：
> "IOC 的核心就是把对象的创建权交给 Spring 容器，而不是自己去 new。在我的代码里，我大量使用了 DI (依赖注入) 来实现解耦。
>
> 最典型的例子就是我的 Controller 层。比如在 **`FileController`** 里，我需要操作数据库，但我没有在代码里手动实例化 `FileRepository`。
>
> 我是在成员变量上加了 **`@Autowired`** 注解。这样项目一启动，Spring 容器就会自动把配置好的 Repository 实例注入进来。
>
> 这样做的好处是，如果以后我要换一种数据库实现，或者做单元测试时想 Mock 一个假的数据库，我根本不用改 Controller 的代码，代码的**可维护性**和**可测试性**都提高了。"

**代码证据**：
> [FileController.java:L36-L37](src/main/java/com/example/firstjava/controller/FileController.java#L36-L37)
> ```java
> @Autowired
> private FileRepository fileRepository;
> ```

---

## 3. 进阶篇：Bean 的生命周期

**面试官问**：
> "Spring Bean 的生命周期是怎样的？"

**你的高分回答（直接背诵）**：
> "Bean 的生命周期主要包括：实例化、属性赋值、初始化、销毁。
>
> 我在项目中实际用到了**初始化**这个阶段。在我的 **`SharingController`** 中，我写了一个 `init()` 方法，并加上了 **`@PostConstruct`** 注解。
>
> 这意味着，当 Spring 容器把这个 Controller 创建好、并且把所有的依赖（比如 Repository）都注入进去之后，会自动回调这个方法。
>
> 我利用这个机制，在系统启动的那一刻自动检查文件上传目录是否存在。如果我不懂生命周期，可能就会把这段逻辑写在构造函数里，但那时依赖可能还没注入，就会报空指针异常。所以用 `@PostConstruct` 是最稳妥的。"

**代码证据**：
> [SharingController.java:L61-L63](src/main/java/com/example/firstjava/controller/SharingController.java#L61-L63)
> ```java
> @PostConstruct
> public void init() {
>     // 检查目录逻辑...
> }
> ```

---

## 4. 安全篇：Spring Security 认证流程

**面试官问**：
> "Spring Security 是怎么做登录的？"

**你的高分回答（直接背诵）**：
> "Spring Security 是基于过滤器链的。在我的项目中，我实现了核心接口 **`UserDetailsService`**。
>
> 具体逻辑是：
> 1. 用户在前台输入账号密码。
> 2. Security 框架自动调用我写的 **`CustomUserDetailsService`** 里的 `loadUserByUsername` 方法。
> 3. 我在这个方法里通过 JPA 从 MySQL 查出用户信息。
> 4. 然后框架会自动拿着用户输入的密码，跟我数据库里存的**加密密码**（BCrypt Hash）进行比对。
>
> 这种方式比自己手写 Session 和 Cookie 更加安全和规范。"

**代码证据**：
> [CustomUserDetailsService.java:L18](src/main/java/com/example/firstjava/service/CustomUserDetailsService.java#L18)

---

## 5. 亮点篇：对称加密 vs 非对称加密

**面试官问**：
> "你的项目中用到了什么加密算法？区别是什么？"

**你的高分回答（直接背诵）**：
> "这是一个**混合加密**的方案。
>
> 因为**对称加密**（如 AES）速度快，适合加密大文件，所以在 **`EncryptionService`** 里，我用 AES-256 来加密用户上传的**文件内容**。
>
> 但是 AES 的密钥不好传输，所以在**文件分享**环节，我用了**非对称加密**（ECDH 算法）。
>
> 我利用发送者的私钥和接收者的公钥，协商出一个共享密钥，再用这个共享密钥去加密那个文件的 AES Key。
>
> 这样既享受了 AES 加密大文件的**高性能**，又利用了非对称加密实现了**安全的密钥交换**，确保只有指定接收人能解密。"

**代码证据**：
> [EncryptionService.java:L23](src/main/java/com/example/firstjava/service/EncryptionService.java#L23) (AES 加密)
> [EncryptionService.java:L70](src/main/java/com/example/firstjava/service/EncryptionService.java#L70) (ECDH 密钥协商)

---
