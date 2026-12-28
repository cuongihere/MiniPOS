# MiniPOS

Ứng dụng Android 8 trở lên, Kotlin, Jetpack Compose và Room. Tiếng Việt, tiền đồng, dữ liệu riêng trên máy. Không cần tài khoản hay máy chủ.

[Tải MiniPOS.apk](https://github.com/cuongihere/MiniPOS/releases/latest/download/MiniPOS.apk) · [Các bản build](https://github.com/cuongihere/MiniPOS/actions/workflows/android.yml)

## Chuyển từ bản 1.0.4

MiniPOS 2 cài song song, có kho dữ liệu riêng. Ở app cũ chọn **Cài đặt → Sao lưu dữ liệu**. Ở MiniPOS 2 dùng **Khôi phục từ tệp** trước khi lên đơn mới. Kiểm tra tồn kho và hóa đơn, tránh bán trên hai bản cùng lúc. Khôi phục thay thế toàn bộ dữ liệu của bản đang mở.

## Dùng trên điện thoại

1. Vào **Kho → Thêm hàng**. Nhập tên, giá vốn, giá bán, tồn đầu. Giá nhập theo đồng, không gõ dấu phân cách. Các lần tiếp theo dùng **Nhập / Xuất**. Nhập hàng tính lại giá vốn bình quân, làm tròn tới đồng.
2. Chọn bánh răng để đặt tên shop, thông tin trên bill và IP máy in. Điện thoại và máy in cần kết nối được với nhau trong mạng nội bộ. Thử cổng TCP 9100, 576 điểm (đổi sang 512 nếu bị cắt mép). Bấm **In thử**, sau đó **Lưu cài đặt**.
3. **Bán hàng** → chạm tên hoặc dấu cộng. Chạm số lượng để nhập nhanh. Mở giỏ, thay **Đơn giá riêng** dưới từng sản phẩm nếu cần (kể cả 0 để tặng). Giá này theo hóa đơn, không đổi giá niêm yết hay giá vốn. Nhập giảm giá hoặc phí giao nếu có, sau đó lưu. Hàng đã bán tự trừ kho, không xuất kho thủ công lần nữa.
4. Trong **Hóa đơn**, mở đơn để sửa, hủy, chia sẻ PNG hoặc in lại. Hủy hoàn kho và loại đơn khỏi báo cáo. Sửa thay thế đơn ban đầu, giữ ngày bán và đơn giá dòng cũ. Lãi gộp bằng tiền hàng sau giảm trừ giá vốn, không tính phí giao thu hộ.
5. **Cài đặt → Sao lưu dữ liệu** tạo tệp JSON chứa cả thông tin khách. Giữ tệp riêng tư. Khôi phục thay toàn bộ dữ liệu. Sao lưu trước khi đổi máy, cài bản mới hoặc gỡ ứng dụng. Gỡ app làm mất dữ liệu trên máy.

## Phạm vi bản thử

- APK thử nghiệm ký debug trên từng máy build. Nếu Android báo chữ ký không khớp, hãy xuất và kiểm tra tệp sao lưu trước khi gỡ bản cũ, rồi khôi phục trong bản mới.
- Máy in K80 cần nhận ESC/POS qua TCP. Thử **ESC *** (ảnh theo dải), **Raster** (GS v 0) hoặc **Chữ** (không dấu) rồi lưu chế độ in được. Nếu chỉ chế độ chữ hoạt động, thử 512 điểm với hai kiểu ảnh. Tự kết nối lại một lần nếu chưa gửi byte đầu. Không tự gửi lại sau lỗi ghi. Đã gửi không xác nhận giấy đã ra. Sau lỗi xem lại giấy và mục Hóa đơn trước khi in lại. Không giữ hàng chờ khi đóng app.
- Bán theo đơn vị nguyên, tối đa 100 dòng/đơn. Lịch sử trên màn hình kho hiển thị 100 biến động gần nhất mỗi mặt hàng. Dành cho một điện thoại và cửa hàng nhỏ. Dữ liệu lưu dưới dạng ảnh chụp trạng thái chia khối trong giao dịch SQLite. Giỏ chưa thanh toán chỉ lưu trong bộ nhớ.
- Phiếu bán hàng dùng nội bộ. Không tích hợp hóa đơn điện tử.

## Phát triển

Dùng JDK 17, Android SDK 35 và Gradle 8.9. Chạy `gradle testDebugUnitTest assembleDebug`. File ở `app/build/outputs/apk/debug/app-debug.apk`. Workflow Android kiểm tra chữ ký và tạo bản phát hành. Workflow Android phone test có thể chạy thủ công để kiểm tra thêm trên trình giả lập.
