package cn.iocoder.yudao.module.ai1.util;

import com.google.common.collect.ImmutableList;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link AiSandboxCommandUtils} 的单元测试
 *
 * @author 芋道源码
 */
public class AiSandboxCommandUtilsTest {

    private static final List<String> ALLOWED = ImmutableList.of("echo", "ls", "cat", "python3");

    @Test
    public void testValidateCommand_unlimited() {
        // 没有配置允许的命令、命令为空时不限制
        assertNull(AiSandboxCommandUtils.validateCommand("rm -rf /", null));
        assertNull(AiSandboxCommandUtils.validateCommand("rm -rf /", ImmutableList.of()));
        assertNull(AiSandboxCommandUtils.validateCommand(" ", ALLOWED));
        assertNull(AiSandboxCommandUtils.validateCommand(null, ALLOWED));
    }

    @Test
    public void testValidateCommand_allowed() {
        // 单条命令、管道、逻辑与或、分号、换行、后台、子 Shell
        assertNull(AiSandboxCommandUtils.validateCommand("ls -l", ALLOWED));
        assertNull(AiSandboxCommandUtils.validateCommand("cat a.txt | python3 -c 'print(1)' && echo ok || echo fail; ls", ALLOWED));
        assertNull(AiSandboxCommandUtils.validateCommand("echo a\necho b &\n(ls; cat a.txt)", ALLOWED));
        // 环境变量赋值、Shell 关键字、条件测试不是命令
        assertNull(AiSandboxCommandUtils.validateCommand("LANG=C PYTHONPATH=. python3 a.py", ALLOWED));
        assertNull(AiSandboxCommandUtils.validateCommand("A=1", ALLOWED));
        assertNull(AiSandboxCommandUtils.validateCommand("for f in *.txt; do cat \"$f\"; done", ALLOWED));
        assertNull(AiSandboxCommandUtils.validateCommand("if [ -f a.txt ]; then cat a.txt; else echo none; fi", ALLOWED));
        assertNull(AiSandboxCommandUtils.validateCommand("while ! ls a.txt; do echo wait; done", ALLOWED));
        assertNull(AiSandboxCommandUtils.validateCommand("if ls a.txt; then echo ok; elif cat b.txt; then echo b; fi", ALLOWED));
        // 引号、转义里的分隔符不拆分
        assertNull(AiSandboxCommandUtils.validateCommand("echo 'a; rm -rf b' \"c && rm d\" e\\;rm", ALLOWED));
        assertNull(AiSandboxCommandUtils.validateCommand("python3 -c 'import os; print(os.getcwd())'", ALLOWED));
        // 重定向里的 & 不是分隔符；注释不是命令
        assertNull(AiSandboxCommandUtils.validateCommand("ls a 2>&1 | cat", ALLOWED));
        assertNull(AiSandboxCommandUtils.validateCommand("ls a &> out.txt", ALLOWED));
        assertNull(AiSandboxCommandUtils.validateCommand("# rm -rf a\nls # rm b", ALLOWED));
        assertNull(AiSandboxCommandUtils.validateCommand("echo a#b", ALLOWED));
        // here-document 的正文不是命令
        assertNull(AiSandboxCommandUtils.validateCommand("cat <<'EOF' > a.txt\nrm -rf b\nEOF\nls", ALLOWED));
        assertNull(AiSandboxCommandUtils.validateCommand("cat <<-EOF\n\trm -rf b\n\tEOF\necho done", ALLOWED));
        // 会展开的正文：普通文本、变量、转义的 $( 可以用；带引号的结束标记不展开，正文里的 $(、反引号只是文本
        assertNull(AiSandboxCommandUtils.validateCommand("cat <<EOF > a.txt\nhello $HOME, price \\$(1)\nEOF\nls", ALLOWED));
        assertNull(AiSandboxCommandUtils.validateCommand("cat <<'EOF'\n$(rm a) `rm b`\nEOF", ALLOWED));
        assertNull(AiSandboxCommandUtils.validateCommand("cat <<\"EOF\"\n$(rm a)\nEOF\ncat <<\\EOF\n`rm b`\nEOF", ALLOWED));
    }

    @Test
    public void testValidateCommand_rejected() {
        // 列表外的命令：任意一段不通过即拒绝
        assertEquals("命令 rm 不在沙箱配置允许执行的命令里，允许的命令：echo、ls、cat、python3",
                AiSandboxCommandUtils.validateCommand("rm -rf a", ALLOWED));
        assertRejected("rm", "ls && rm -rf a");
        assertRejected("rm", "ls | rm");
        assertRejected("rm", "ls; rm a");
        assertRejected("rm", "ls\nrm a");
        assertRejected("rm", "ls & rm a");
        assertRejected("rm", "(ls) ; (rm a)");
        assertRejected("rm", "LANG=C rm a");
        assertRejected("rm", "if ls; then rm a; fi");
        // if、elif、while、until 的条件同样校验
        assertRejected("rm", "if rm a; then ls; fi");
        assertRejected("rm", "if ! rm a; then ls; fi");
        assertRejected("rm", "if ls; then ls; elif rm a; then ls; fi");
        assertRejected("rm", "while rm a; do ls; done");
        assertRejected("rm", "until rm a; do ls; done");
        assertRejected("rm", "for f in *; do rm $f; done");
        assertRejected("rm", "{ rm a; }");
        assertRejected("rm", "'rm' a");
        assertRejected("rm", "r\\m a");
        assertRejected("rm", "cat <<EOF\nbody\nEOF\nrm a");
        // 带路径、以变量开头的命令不通过
        assertRejected("/bin/ls", "/bin/ls");
        assertRejected("./run.sh", "./run.sh");
        assertRejected("$CMD", "$CMD a");
        // 命令替换、进程替换；会展开的 here-document 正文里的命令替换（含续行拼出的）
        for (String command : ImmutableList.of("echo $(rm a)", "echo `rm a`", "echo \"$(rm a)\"", "cat <(rm a)", "ls > >(rm a)",
                "cat <<EOF\n$(rm a)\nEOF", "cat <<-EOF\n\t`rm a`\n\tEOF", "cat <<EOF\n$\\\n(rm a)\nEOF",
                "cat <<'A' <<B\n$(ls)\nA\n$(rm a)\nB")) {
            String reason = AiSandboxCommandUtils.validateCommand(command, ALLOWED);
            assertNotNull(reason, command);
            assertTrue(reason.contains("命令替换"), reason);
        }
        // 单引号内的 $( 只是文本
        assertNull(AiSandboxCommandUtils.validateCommand("echo '$(rm a)'", ALLOWED));
    }

    private static void assertRejected(String command, String commandLine) {
        String reason = AiSandboxCommandUtils.validateCommand(commandLine, ALLOWED);
        assertNotNull(reason, commandLine);
        assertTrue(reason.startsWith("命令 " + command + " 不在沙箱配置允许执行的命令里"), reason);
    }

}
