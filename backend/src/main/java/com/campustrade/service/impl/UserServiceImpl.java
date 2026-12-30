package com.campustrade.service.impl;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.campustrade.common.JwtUtil;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.springframework.dao.DuplicateKeyException;
import java.util.Locale;
import com.campustrade.dto.LoginDto;
import com.campustrade.dto.RegisterDto;
import com.campustrade.entity.User;
import com.campustrade.mapper.UserMapper;
import com.campustrade.service.UserService;
import com.campustrade.vo.UserInfoVo;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import com.campustrade.service.CampusEmail;
import java.util.HashMap;
import java.util.Map;

@Service
public class UserServiceImpl implements UserService {
    @Autowired private UserMapper userMapper;
    @Autowired private CampusEmail campus;
    @Autowired private BCryptPasswordEncoder passwordEncoder;
    @Autowired private JwtUtil jwtUtil;

    @Override
    public Map<String,Object> login(LoginDto dto) {
        User user = null;
        // 先按手机号查找，再按用户名查找（兼容管理员）
        if (dto.getAccount().matches("\\d+")) {
            user = userMapper.selectOne(new LambdaQueryWrapper<User>()
                .eq(User::getPhone, dto.getAccount()));
        }
        if (user == null) {
            user = userMapper.selectOne(new LambdaQueryWrapper<User>()
                .eq(User::getUsername, dto.getAccount()));
        }
        if (user == null || !passwordEncoder.matches(dto.getPassword(), user.getPassword())) {
            throw new RuntimeException("账号或密码错误");
        }
        if (user.getStatus() != null && user.getStatus() == 0) {
            throw new RuntimeException("账户已被禁用");
        }
        String token = jwtUtil.generateToken(user.getId(), user.getRole());
        UserInfoVo userInfo = new UserInfoVo();
        BeanUtils.copyProperties(user, userInfo);
        userInfo.setCampusVerified(campus.verified(user.getId()));
        Map<String,Object> result = new HashMap<>();
        result.put("token", token);
        result.put("userInfo", userInfo);
        return result;
    }

    public static class ContactConflict extends RuntimeException {
        public ContactConflict(String message) { super(message); }
    }

    private String normalizeEmail(String value) {
        return value == null || value.isBlank() ? null : value.strip().toLowerCase(Locale.ROOT);
    }

    private String normalizePhone(String value) {
        String phone = value.strip();
        if (!phone.matches("1[3-9][0-9]{9}")) throw new IllegalArgumentException("手机号格式不正确");
        return phone;
    }

    private void checkContacts(Long id, String phone, String email) {
        if (phone != null && userMapper.exists(new LambdaQueryWrapper<User>()
                .eq(User::getPhone, phone).ne(id != null, User::getId, id)))
            throw new ContactConflict("该手机号已被使用");
        if (email != null && userMapper.exists(new LambdaQueryWrapper<User>()
                .eq(User::getEmail, email).ne(id != null, User::getId, id)))
            throw new ContactConflict("该联系邮箱已被使用");
    }

    private void saveContacts(Long id, String phone, String email, Runnable write) {
        checkContacts(id, phone, email);
        try {
            write.run();
        } catch (DuplicateKeyException conflict) {
            // A concurrent request may have claimed the same value after the pre-check.
            checkContacts(id, phone, email);
            throw new ContactConflict("账号信息已被使用，请刷新后重试");
        }
    }

    @Override
    public void register(RegisterDto dto) {
        User user = new User();
        BeanUtils.copyProperties(dto, user);
        user.setPhone(normalizePhone(dto.getPhone()));
        user.setEmail(normalizeEmail(dto.getEmail()));
        user.setPassword(passwordEncoder.encode(dto.getPassword()));
        // A previous owner may still have the original generated username after changing phone.
        String username = "u_" + user.getPhone();
        user.setUsername(userMapper.exists(new LambdaQueryWrapper<User>().eq(User::getUsername, username))
                ? "u_" + java.util.UUID.randomUUID() : username);
        // 检查昵称是否唯一
        if (dto.getNickname() != null && !dto.getNickname().isEmpty()) {
            User nickExist = userMapper.selectOne(new LambdaQueryWrapper<User>().eq(User::getNickname, dto.getNickname()));
            if (nickExist != null) throw new RuntimeException("昵称已被使用");
        }
        user.setRole("USER");
        user.setStatus(1);
        saveContacts(null, user.getPhone(), user.getEmail(), () -> userMapper.insert(user));
    }

    @Override
    public UserInfoVo getProfile(Long userId) {
        User user = userMapper.selectById(userId);
        if (user == null) throw new RuntimeException("用户不存在");
        UserInfoVo vo = new UserInfoVo();
        BeanUtils.copyProperties(user, vo);
        vo.setCampusVerified(campus.verified(userId));
        return vo;
    }

    @Override
    public void updateProfile(Long userId, UserInfoVo vo) {
        // 检查昵称是否唯一
        if (vo.getNickname() != null && !vo.getNickname().isEmpty()) {
            User nickExist = userMapper.selectOne(new LambdaQueryWrapper<User>()
                .eq(User::getNickname, vo.getNickname()).ne(User::getId, userId));
            if (nickExist != null) throw new RuntimeException("昵称已被使用");
        }
        String phone = vo.getPhone() == null ? null : normalizePhone(vo.getPhone());
        String email = normalizeEmail(vo.getEmail());
        User user = new User();
        user.setId(userId);
        user.setNickname(vo.getNickname());
        user.setPhone(phone);
        user.setAvatar(vo.getAvatar());
        // Omitted fields stay unchanged. An explicitly blank email clears the address.
        var update = new LambdaUpdateWrapper<User>().eq(User::getId, userId)
                .set(vo.getEmail() != null, User::getEmail, email);
        saveContacts(userId, phone, email, () -> userMapper.update(user, update));
    }

    @Override
    public User getById(Long id) {
        return userMapper.selectById(id);
    }

    @Override
    public void changePassword(Long userId, String oldPassword, String newPassword) {
        User user = userMapper.selectById(userId);
        if (user == null) throw new RuntimeException("用户不存在");
        if (!passwordEncoder.matches(oldPassword, user.getPassword())) {
            throw new RuntimeException("原密码错误");
        }
        user.setPassword(passwordEncoder.encode(newPassword));
        userMapper.updateById(user);
    }
}
