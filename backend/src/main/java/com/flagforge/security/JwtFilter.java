package com.flagforge.security;
import com.flagforge.identity.UserAccountRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Collections;
import java.util.UUID;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
public class JwtFilter extends OncePerRequestFilter {
    private final JwtService jwtService;
    private final UserAccountRepository users;
    public JwtFilter(JwtService jwtService,UserAccountRepository users){this.jwtService=jwtService;this.users=users;}
    @Override protected void doFilterInternal(HttpServletRequest request,HttpServletResponse response,FilterChain chain)throws ServletException,IOException{
        String authorization=request.getHeader("Authorization");
        if(authorization!=null&&authorization.startsWith("Bearer ")){
            try{
                UUID id=jwtService.subject(authorization.substring(7));
                users.findById(id).ifPresent(user->SecurityContextHolder.getContext().setAuthentication(
                    new UsernamePasswordAuthenticationToken(user.getEmail(),null,Collections.emptyList())));
            }catch(RuntimeException ignored){}
        }
        chain.doFilter(request,response);
    }
}
