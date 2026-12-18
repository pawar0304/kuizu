package com.kuizu.controller;

import com.kuizu.dto.AdminLoginDto;
import com.kuizu.dto.AdminSignupDto;
import com.kuizu.entity.Admin;
import com.kuizu.service.AdminService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/admin")
public class AdminController {

    @Autowired
    private AdminService adminService;

    @PostMapping("/login")
    public ResponseEntity<?> login(@RequestBody AdminLoginDto loginDto) {
        Admin admin = adminService.login(loginDto.getUsername(), loginDto.getPassword());
        if (admin != null) {
            Map<String, Object> response = new HashMap<>();
            response.put("id", admin.getId());
            response.put("username", admin.getUsername());
            response.put("message", "Login successful");
            return ResponseEntity.ok(response);
        } else {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body("Invalid credentials");
        }
    }

    @PostMapping("/signup")
    public ResponseEntity<?> signup(@RequestBody AdminSignupDto signupDto) {
        try {
            Admin newAdmin = adminService.registerAdmin(signupDto.getUsername(), signupDto.getPassword());
            Map<String, Object> response = new HashMap<>();
            response.put("id", newAdmin.getId());
            response.put("username", newAdmin.getUsername());
            response.put("message", "Signup successful");
            return ResponseEntity.ok(response);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(e.getMessage());
        }
    }
    
}
