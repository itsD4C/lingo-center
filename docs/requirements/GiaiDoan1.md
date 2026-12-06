có 1 trung tâm ngoại ngữ tên là lingo, trung tâm dạy tiếng anh teinegs nhật và tiếng hàn đối tượng là người đi làm là sinh viên và là thiếu nhi
hiện tại thì trung tâm đnag được quản lý bằng excel
yêu cầu: tạo ra 1 phần mềm quản lý
hình dung là kí hợp đồng với nhau dài hạn làm theo tưng giai đoạn mỗi gian đoạn có tính năng yêu cầu nhưng sau khi đó có thể thay đổi
yêu cầu 1: quản lý học viên và khóa học
file excel hiện tại đang gặp 1 vấn đề là những người quản lý trước thì có lỗi học phí bị âm, và có một học viên bị trùng ID 
cụ thể hơn là dữ liệu của trugn tâm gòm:
1 là mã khóa học, và mã khóa này là dạng chuỗi và có tối đa là 6 kí tự
2 là tên khóa học
3 là ngôn ngữ
4 là level - trình đô (1 - 2 ...)

tổng sinh viên toàn trung tâm 10000

mỗi khóa như này sẽ có:
    số buoir học
    số phút của mỗi buổi
    học phí của nó
    và số sinh viên tối đa là bao nhiêu

trung tâm có những quy đinh về dữ liệu:

số phút học ko được quá 180 phút và không ít hơn 45 phút trong 1
chỉ số tối đa của các khóa là 30
là tất cả khóa ko được quá 30, nhưng mỗi khóa học riêng có chỉ số sinh viên mỗi sinh thì khác nhau
với mỗi khóa học thì nhu cầu là:
quản lý được danh sách khóa học
cho biết tổng số giờ học của một khóa

đôi với học viên
có mã học viên: luôn bắt đầu bằng 2 cái kí tự HV + 4 chữ số (vd: 0001)
họ tên, năm sinh, sđt, và ghi chú riêng cho mỗi hv (ghi chú tối đa 200 kí tự)

trung tâm còn muốn quản lý được danh sách học viên đang có
trong cái chương trình hiện tại có tổng cộng bao nhiêu hồ sơ học viên đã được tại


các khóa học được phép được trùng nhau không

tổng 200 khóa
1 khóa là 30 triệu, số lượng tối thiểu mở lớp là 1 học viên
quản lý danh sách khóa học và sinh viên thì chưa nghĩ ra:
chỉ có nhập dữ liệu vô và print danh sách ra
tìm cách import từ excel lên hệ thống, còn thêm học viên mới thì thủ công (tự thêm)

học viên có thể học nhiều khóa

*khóa riêng và sinh viên và riêng
##################################################

