/// Mô hình người dùng tương ứng bảng `users` trong cơ sở dữ liệu.
class UserModel {
  const UserModel({
    required this.id,
    required this.fullName,
    required this.phone,
    this.email,
    required this.role,
    this.avatarUrl,
    this.isActive = true,
  });

  final int id;
  final String fullName;
  final String phone;
  final String? email;
  final String role;
  final String? avatarUrl;
  final bool isActive;

  factory UserModel.fromJson(Map<String, dynamic> json) {
    return UserModel(
      id: (json['id'] as num).toInt(),
      fullName: (json['full_name'] as String?) ??
          (json['fullName'] as String?) ??
          '',
      phone: (json['phone'] as String?) ?? '',
      email: json['email'] as String?,
      role: (json['role'] as String?) ?? 'relative',
      avatarUrl: (json['avatar_url'] as String?) ?? (json['avatarUrl'] as String?),
      isActive: (json['is_active'] as bool?) ?? (json['isActive'] as bool?) ?? true,
    );
  }

  Map<String, dynamic> toJson() {
    return <String, dynamic>{
      'id': id,
      'full_name': fullName,
      'phone': phone,
      'email': email,
      'role': role,
      'avatar_url': avatarUrl,
      'is_active': isActive,
    };
  }
}
