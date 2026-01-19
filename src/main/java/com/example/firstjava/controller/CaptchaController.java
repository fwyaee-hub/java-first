package com.example.firstjava.controller;

import com.example.firstjava.util.CaptchaUtil;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

import javax.imageio.ImageIO;
import java.io.IOException;

@Controller
public class CaptchaController {

    @GetMapping("/captcha")
    public void getCaptcha(HttpServletRequest request, HttpServletResponse response) throws IOException {
        CaptchaUtil.CaptchaResult captcha = CaptchaUtil.generateCaptcha();
        request.getSession().setAttribute("captcha", captcha.getCode());
        
        response.setContentType("image/png");
        ImageIO.write(captcha.getImage(), "png", response.getOutputStream());
    }
}
