package com.intelliflow.service;
import com.intelliflow.entity.User;
import com.intelliflow.repository.UserRepository;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
/** Resolves the authenticated user (JWT subject = email) for owner filtering. */
@Service
public class CurrentUser {
 private final UserRepository users;
 public CurrentUser(UserRepository users){this.users=users;}
 public User require(){
   var auth=SecurityContextHolder.getContext().getAuthentication();
   if(auth==null||auth.getName()==null) throw new IllegalArgumentException("Not authenticated");
   return users.findByEmail(auth.getName())
     .orElseThrow(()->new IllegalArgumentException("User not found (demo workspace may have expired)"));
 }
 public Long id(){return require().getId();}
}
