package com.pipewise.auth;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.pipewise.common.ApiException;
import com.pipewise.engine.entity.SysUser;
import com.pipewise.engine.mapper.SysUserMapper;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;

/** 用户与密码校验（11 章权限矩阵的落地版本） */
@Service
public class AuthService implements ApplicationRunner {

    private final SysUserMapper userMapper;
    private final TokenService tokens;
    private final SecureRandom random = new SecureRandom();

    public AuthService(SysUserMapper userMapper, TokenService tokens) {
        this.userMapper = userMapper;
        this.tokens = tokens;
    }

    public record LoginResult(String token, String username, String displayName, String roles) {}

    public LoginResult login(String username, String password) {
        SysUser user = userMapper.selectOne(new QueryWrapper<SysUser>().eq("username", username));
        if (user == null || !Boolean.TRUE.equals(user.getActive())) {
            throw new ApiException(401, "BAD_CREDENTIALS", "用户名或密码错误");
        }
        if (!hash(password, user.getSalt()).equals(user.getPasswordHash())) {
            throw new ApiException(401, "BAD_CREDENTIALS", "用户名或密码错误");
        }
        return new LoginResult(tokens.issue(user.getUsername(), user.getRoles()),
                user.getUsername(), user.getDisplayName(), user.getRoles());
    }

    public String hash(String password, String salt) {
        try {
            PBEKeySpec spec = new PBEKeySpec(password.toCharArray(), salt.getBytes(), 120_000, 256);
            byte[] digest = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
            return HexFormat.of().formatHex(digest);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private void seed(String username, String password, String display, String roles) {
        if (userMapper.selectCount(new QueryWrapper<SysUser>().eq("username", username)) > 0) return;
        SysUser user = new SysUser();
        user.setUsername(username);
        user.setDisplayName(display);
        user.setRoles(roles);
        user.setActive(true);
        byte[] salt = new byte[16];
        random.nextBytes(salt);
        user.setSalt(Base64.getEncoder().encodeToString(salt));
        user.setPasswordHash(hash(password, user.getSalt()));
        user.setCreatedAt(java.time.OffsetDateTime.now());
        userMapper.insert(user);
    }

    @Override
    public void run(ApplicationArguments args) {
        seed("admin", "admin123", "平台管理员", "ADMIN,DESIGNER,APPROVER");
        seed("designer", "designer123", "流程设计者", "DESIGNER,APPROVER");
        seed("approver", "approver123", "审批人", "APPROVER");
    }
}
