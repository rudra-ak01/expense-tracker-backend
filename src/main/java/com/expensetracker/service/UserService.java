package com.expensetracker.service;

import com.expensetracker.dto.request.ChangePasswordRequest;
import com.expensetracker.dto.request.LoginRequest;
import com.expensetracker.dto.request.ProfileUpdateRequest;
import com.expensetracker.dto.request.RegisterRequest;
import com.expensetracker.dto.response.LoginResponse;
import com.expensetracker.dto.response.ProfileResponse;
import com.expensetracker.dto.response.UserResponse;

public interface UserService {
   UserResponse registerUser(RegisterRequest request);
   LoginResponse loginUser(LoginRequest request);
   ProfileResponse getProfile();

   // Current user's editable profile details, pre-filled for the profile form
   ProfileUpdateRequest getProfileForm();

   void updateProfile(ProfileUpdateRequest request);

   // Throws InvalidCredentialsException if the current password is wrong
   void changePassword(ChangePasswordRequest request);
}
