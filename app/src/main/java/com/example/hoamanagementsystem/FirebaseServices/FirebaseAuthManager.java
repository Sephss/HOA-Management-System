package com.example.hoamanagementsystem.FirebaseServices;

import com.example.hoamanagementsystem.FirebaseServices.callback.ApprovedConsentCallback;
import com.example.hoamanagementsystem.FirebaseServices.callback.LocationCheckerCallback;
import com.example.hoamanagementsystem.FirebaseServices.callback.LoginUserCallback;
import com.example.hoamanagementsystem.FirebaseServices.callback.RegisterHomeownerRenterCallback;
import com.example.hoamanagementsystem.FirebaseServices.callback.UserDatasCallback;
import com.example.hoamanagementsystem.Model.ConsentModel;
import com.example.hoamanagementsystem.Model.HomeOwnerRentersModel;
import com.example.hoamanagementsystem.Model.LocationCheckerModel;
import com.google.firebase.FirebaseNetworkException;
import com.google.firebase.auth.AuthCredential;
import com.google.firebase.auth.EmailAuthProvider;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;

public class FirebaseAuthManager {
    private static FirebaseAuth firebaseAuth;

    public static FirebaseAuth getAuth() {
        if(firebaseAuth == null) {
            firebaseAuth = FirebaseAuth.getInstance();
        }
        return firebaseAuth;
    }
    public static void loginUser(String email, String password, LoginUserCallback callback) {
        getAuth().signInWithEmailAndPassword(email, password).addOnCompleteListener(task -> {
            if (task.isSuccessful()) {
                FirebaseUser firebaseUser = getCurrentUser();

                if (firebaseUser != null) {
                    // Force refresh to get the latest verification status from Firebase servers
                    firebaseUser.reload().addOnCompleteListener(reloadTask -> {
                        if (reloadTask.isSuccessful()) {
                            if (!firebaseUser.isEmailVerified()) {
                                getAuth().signOut(); // don't leave them signed in unverified
                                callback.onFailure("Please verify your email before logging in.");
                                return;
                            }

                            String uid = firebaseUser.getUid();
                            FirebaseDatabaseManager.getUserDatas(uid, new UserDatasCallback() {
                                @Override
                                public void onSuccess(HomeOwnerRentersModel user) {
                                    callback.onSuccess(firebaseUser, user);
                                }

                                @Override
                                public void onFailure(String message) {
                                    callback.onFailure(message);
                                }
                            });
                        } else {
                            callback.onFailure("Failed to refresh user status.");
                        }
                    });
                } else {
                    callback.onFailure("Failed to get user UID.");
                }
            } else {
                callback.onFailure("Incorrect email or password");
            }
        }).addOnFailureListener(failedTask -> {
            callback.onFailure(failedTask.getMessage());
        });
    }
    public static void signupUser(String email, String password, HomeOwnerRentersModel homeOwnerRentersModel, RegisterHomeownerRenterCallback callback) {
        getAuth().createUserWithEmailAndPassword(email, password).addOnCompleteListener(task -> {
            if (task.isSuccessful()) {
                FirebaseUser firebaseUser = getAuth().getCurrentUser();

                if (firebaseUser != null) {
                    String uid = firebaseUser.getUid();

                    homeOwnerRentersModel.setUid(uid);

                    String timestamp = String.valueOf(System.currentTimeMillis());

                    ConsentModel consentData = new ConsentModel(homeOwnerRentersModel.getFirstName() + " " + homeOwnerRentersModel.getLastName(), timestamp, "Yes", "Registration", uid, uid);

                    FirebasePrivacyConsentManager.giveConsent(consentData, new ApprovedConsentCallback() {
                        @Override
                        public void onSuccess(String success) {
                            FirebaseDatabaseManager.saveUser(homeOwnerRentersModel, new RegisterHomeownerRenterCallback() {
                                @Override
                                public void onSuccess(String success) {
                                    // Data saved successfully, now send verification email

                                    LocationCheckerModel data = new LocationCheckerModel(uid, homeOwnerRentersModel.getBlock(), homeOwnerRentersModel.getLot(), homeOwnerRentersModel.getStreet(), homeOwnerRentersModel.getLavanyaPhaseType());

                                  FirebaseLocationChckerManager.saveUserLocation(data, new LocationCheckerCallback() {
                                      @Override
                                      public void onSuccess(String success) {
                                          firebaseUser.sendEmailVerification().addOnCompleteListener(verifyTask -> {
                                              if (verifyTask.isSuccessful()) {
                                                  callback.onSuccess(success);
                                              } else {
                                                  // Account + data exist, but verification email failed to send.
                                                  // Don't roll back the account for this — just let the caller know.
                                                  callback.onFailure("Account created but failed to send verification email: " +
                                                          (verifyTask.getException() != null
                                                                  ? verifyTask.getException().getMessage()
                                                                  : "Unknown error"));
                                              }
                                          });
                                      }

                                      @Override
                                      public void onFailure(String failed) {
                                          firebaseUser.delete().addOnCompleteListener(deleteTask -> {
                                              callback.onFailure(failed);
                                          });
                                      }
                                  });
                                }

                                @Override
                                public void onFailure(String failed) {
                                    firebaseUser.delete().addOnCompleteListener(deleteTask -> {
                                        callback.onFailure(failed);
                                    });
                                }
                            });
                        }

                        @Override
                        public void onFailure(String failed) {
                            callback.onFailure(failed);
                        }
                    });

                } else {
                    callback.onFailure("Failed to get user UID");
                }
            } else {
                callback.onFailure(
                        task.getException() != null
                                ? task.getException().getMessage()
                                : "Registration failed.");
            }
        }).addOnFailureListener(e -> {
            callback.onFailure(e.getMessage());
        });
    }
    public static FirebaseUser getCurrentUser() {
        return getAuth().getCurrentUser();
    }
    public static String getCurrentUserUid() {
        FirebaseUser user = getCurrentUser();
        return (user != null) ? user.getUid() : null;
    }
    public static void logout() {
        if (firebaseAuth != null) {
            firebaseAuth.signOut();
        }
    }
    public static void resendEmailVerification(RegisterHomeownerRenterCallback callback) {
        FirebaseUser firebaseUser = getAuth().getCurrentUser();

        if (firebaseUser == null) {
            callback.onFailure("No user is currently signed in.");
            return;
        }

        firebaseUser.sendEmailVerification().addOnCompleteListener(task -> {
            if (task.isSuccessful()) {
                callback.onSuccess("Verification email sent. Please check your inbox.");
            } else {
                callback.onFailure(
                        task.getException() != null
                                ? task.getException().getMessage()
                                : "Failed to resend verification email."
                );
            }
        });
    }
    public static void sendPasswordResetEmail(String email, RegisterHomeownerRenterCallback callback) {
        if (email == null || email.trim().isEmpty()) {
            callback.onFailure("Please enter your email address.");
            return;
        }

        getAuth().sendPasswordResetEmail(email.trim())
                .addOnCompleteListener(task -> {
                    if (task.isSuccessful()) {
                        callback.onSuccess("Password reset email has been sent. Please check your inbox.");
                    } else {
                        callback.onFailure(
                                task.getException() != null
                                        ? task.getException().getMessage()
                                        : "Failed to send password reset email."
                        );
                    }
                })
                .addOnFailureListener(e -> callback.onFailure(e.getMessage()));
    }
    public static void reauthenticateUser(String email, String password, RegisterHomeownerRenterCallback callback) {
        FirebaseUser firebaseUser = getAuth().getCurrentUser();

        if (firebaseUser == null) {
            callback.onFailure("No user is currently signed in.");
            return;
        }

        AuthCredential credential = EmailAuthProvider.getCredential(email.trim(), password);

        firebaseUser.reauthenticate(credential).addOnCompleteListener(task -> {
            if (task.isSuccessful()) {
                callback.onSuccess("Identity verified.");
            } else if (task.getException() instanceof FirebaseNetworkException) {
                callback.onFailure("No internet connection. Please try again.");
            } else {
                // Same message for wrong email/password so we don't leak which one was wrong
                callback.onFailure("Incorrect email or password.");
            }
        });
    }
}
