using System.IO.IsolatedStorage;
using System.Runtime.InteropServices;
using System.Runtime.Remoting.Messaging;
using Microsoft.Win32.SafeHandles;

namespace System.IO;

/// <summary>Exposes a <see cref="T:System.IO.Stream" /> around a file, supporting both synchronous and asynchronous read and write operations.</summary>
/// <filterpriority>1</filterpriority>
[ComVisible(true)]
public class FileStream : Stream
{
	private delegate int ReadDelegate(byte[] buffer, int offset, int count);

	private delegate void WriteDelegate(byte[] buffer, int offset, int count);

	internal const int DefaultBufferSize = 8192;

	private FileAccess access;

	private bool owner;

	private bool async;

	private bool canseek;

	private long append_startpos;

	private bool anonymous;

	private byte[] buf;

	private int buf_size;

	private int buf_length;

	private int buf_offset;

	private bool buf_dirty;

	private long buf_start;

	private string name = "[Unknown]";

	private IntPtr handle;

	private SafeFileHandle safeHandle;

	/// <summary>Gets a value indicating whether the current stream supports reading.</summary>
	/// <returns>true if the stream supports reading; false if the stream is closed or was opened with write-only access.</returns>
	/// <filterpriority>1</filterpriority>
	public override bool CanRead => access == FileAccess.Read || access == FileAccess.ReadWrite;

	/// <summary>Gets a value indicating whether the current stream supports writing.</summary>
	/// <returns>true if the stream supports writing; false if the stream is closed or was opened with read-only access.</returns>
	/// <filterpriority>1</filterpriority>
	public override bool CanWrite => access == FileAccess.Write || access == FileAccess.ReadWrite;

	/// <summary>Gets a value indicating whether the current stream supports seeking.</summary>
	/// <returns>true if the stream supports seeking; false if the stream is closed or if the FileStream was constructed from an operating-system handle such as a pipe or output to the console.</returns>
	/// <filterpriority>2</filterpriority>
	public override bool CanSeek => canseek;

	/// <summary>Gets a value indicating whether the FileStream was opened asynchronously or synchronously.</summary>
	/// <returns>true if the FileStream was opened asynchronously; otherwise, false.</returns>
	/// <filterpriority>2</filterpriority>
	public virtual bool IsAsync => async;

	/// <summary>Gets the name of the FileStream that was passed to the constructor.</summary>
	/// <returns>A string that is the name of the FileStream.</returns>
	/// <filterpriority>1</filterpriority>
	/// <PermissionSet>
	///   <IPermission class="System.Security.Permissions.FileIOPermission, mscorlib, Version=2.0.3600.0, Culture=neutral, PublicKeyToken=b77a5c561934e089" version="1" Unrestricted="true" />
	/// </PermissionSet>
	public string Name => name;

	/// <summary>Gets the length in bytes of the stream.</summary>
	/// <returns>A long value representing the length of the stream in bytes.</returns>
	/// <exception cref="T:System.NotSupportedException">
	///   <see cref="P:System.IO.FileStream.CanSeek" /> for this stream is false. </exception>
	/// <exception cref="T:System.IO.IOException">An I/O error occurs, such as the file being closed. </exception>
	/// <filterpriority>1</filterpriority>
	public override long Length
	{
		get
		{
			if (handle == MonoIO.InvalidHandle)
			{
				throw new ObjectDisposedException("Stream has been closed");
			}
			if (!CanSeek)
			{
				throw new NotSupportedException("The stream does not support seeking");
			}
			FlushBufferIfDirty();
			long length = MonoIO.GetLength(handle, out var error);
			if (error != MonoIOError.ERROR_SUCCESS)
			{
				throw MonoIO.GetException(GetSecureFileName(name), error);
			}
			return length;
		}
	}

	/// <summary>Gets or sets the current position of this stream.</summary>
	/// <returns>The current position of this stream.</returns>
	/// <exception cref="T:System.NotSupportedException">The stream does not support seeking. </exception>
	/// <exception cref="T:System.IO.IOException">An I/O error occurs. - or -The position was set to a very large value beyond the end of the stream in Windows 98 or earlier.</exception>
	/// <exception cref="T:System.ArgumentOutOfRangeException">Attempted to set the position to a negative value. </exception>
	/// <exception cref="T:System.IO.EndOfStreamException">Attempted seeking past the end of a stream that does not support this. </exception>
	/// <filterpriority>1</filterpriority>
	public override long Position
	{
		get
		{
			if (handle == MonoIO.InvalidHandle)
			{
				throw new ObjectDisposedException("Stream has been closed");
			}
			if (!CanSeek)
			{
				throw new NotSupportedException("The stream does not support seeking");
			}
			return buf_start + buf_offset;
		}
		set
		{
			if (handle == MonoIO.InvalidHandle)
			{
				throw new ObjectDisposedException("Stream has been closed");
			}
			if (!CanSeek)
			{
				throw new NotSupportedException("The stream does not support seeking");
			}
			if (value < 0)
			{
				throw new ArgumentOutOfRangeException("Attempt to set the position to a negative value");
			}
			Seek(value, SeekOrigin.Begin);
		}
	}

	/// <summary>Gets the operating system file handle for the file that the current FileStream object encapsulates.</summary>
	/// <returns>The operating system file handle for the file encapsulated by this FileStream object, or -1 if the FileStream has been closed.</returns>
	/// <exception cref="T:System.Security.SecurityException">The caller does not have the required permission. </exception>
	/// <filterpriority>2</filterpriority>
	/// <PermissionSet>
	///   <IPermission class="System.Security.Permissions.SecurityPermission, mscorlib, Version=2.0.3600.0, Culture=neutral, PublicKeyToken=b77a5c561934e089" version="1" Flags="UnmanagedCode" />
	/// </PermissionSet>
	[Obsolete("Use SafeFileHandle instead")]
	public virtual IntPtr Handle => handle;

	/// <summary>Gets a <see cref="T:Microsoft.Win32.SafeHandles.SafeFileHandle" /> object that represents the operating system file handle for the file that the current <see cref="T:System.IO.FileStream" /> object encapsulates.</summary>
	/// <returns>A <see cref="T:Microsoft.Win32.SafeHandles.SafeFileHandle" /> object that represents the operating system file handle for the file that the current <see cref="T:System.IO.FileStream" /> object encapsulates.</returns>
	/// <filterpriority>1</filterpriority>
	public virtual SafeFileHandle SafeFileHandle
	{
		get
		{
			SafeFileHandle result = ((safeHandle == null) ? new SafeFileHandle(handle, owner) : safeHandle);
			FlushBuffer();
			return result;
		}
	}

	/// <summary>Initializes a new instance of the <see cref="T:System.IO.FileStream" /> class for the specified file handle, with the specified read/write permission.</summary>
	/// <param name="handle">A file handle for the file that the current FileStream object will encapsulate. </param>
	/// <param name="access">A constant that sets the <see cref="P:System.IO.FileStream.CanRead" /> and <see cref="P:System.IO.FileStream.CanWrite" /> properties of the FileStream object. </param>
	/// <exception cref="T:System.ArgumentException">
	///   <paramref name="access" /> is not a field of <see cref="T:System.IO.FileAccess" />. </exception>
	/// <exception cref="T:System.Security.SecurityException">The caller does not have the required permission. </exception>
	/// <exception cref="T:System.IO.IOException">An I/O error occurs, such as a disk error.-or-The stream has been closed. </exception>
	/// <exception cref="T:System.UnauthorizedAccessException">The <paramref name="access" /> requested is not permitted by the operating system for the specified file handle, such as when <paramref name="access" /> is Write or ReadWrite and the file handle is set for read-only access. </exception>
	[Obsolete("Use FileStream(SafeFileHandle handle, FileAccess access) instead")]
	public FileStream(IntPtr handle, FileAccess access)
		: this(handle, access, ownsHandle: true, 8192, isAsync: false)
	{
	}

	/// <summary>Initializes a new instance of the <see cref="T:System.IO.FileStream" /> class for the specified file handle, with the specified read/write permission and FileStream instance ownership.</summary>
	/// <param name="handle">A file handle for the file that the current FileStream object will encapsulate. </param>
	/// <param name="access">A constant that gets the <see cref="P:System.IO.FileStream.CanRead" /> and <see cref="P:System.IO.FileStream.CanWrite" /> properties of the FileStream object. </param>
	/// <param name="ownsHandle">true if the file handle will be owned by this FileStream instance; otherwise, false. </param>
	/// <exception cref="T:System.ArgumentException">
	///   <paramref name="access" /> is not a field of <see cref="T:System.IO.FileAccess" />. </exception>
	/// <exception cref="T:System.Security.SecurityException">The caller does not have the required permission. </exception>
	/// <exception cref="T:System.IO.IOException">An I/O error occurs, such as a disk error.-or-The stream has been closed. </exception>
	/// <exception cref="T:System.UnauthorizedAccessException">The <paramref name="access" /> requested is not permitted by the operating system for the specified file handle, such as when <paramref name="access" /> is Write or ReadWrite and the file handle is set for read-only access. </exception>
	[Obsolete("Use FileStream(SafeFileHandle handle, FileAccess access) instead")]
	public FileStream(IntPtr handle, FileAccess access, bool ownsHandle)
		: this(handle, access, ownsHandle, 8192, isAsync: false)
	{
	}

	/// <summary>Initializes a new instance of the <see cref="T:System.IO.FileStream" /> class for the specified file handle, with the specified read/write permission, FileStream instance ownership, and buffer size.</summary>
	/// <param name="handle">A file handle for the file that this FileStream object will encapsulate. </param>
	/// <param name="access">A constant that gets the <see cref="P:System.IO.FileStream.CanRead" /> and <see cref="P:System.IO.FileStream.CanWrite" /> properties of the FileStream object. </param>
	/// <param name="ownsHandle">true if the file handle will be owned by this FileStream instance; otherwise, false. </param>
	/// <param name="bufferSize">A positive <see cref="T:System.Int32" /> value greater than 0 indicating the buffer size. For <paramref name="bufferSize" /> values between one and eight, the actual buffer size is set to eight bytes.</param>
	/// <exception cref="T:System.ArgumentOutOfRangeException">
	///   <paramref name="bufferSize" /> is negative. </exception>
	/// <exception cref="T:System.IO.IOException">An I/O error occurs, such as a disk error.-or-The stream has been closed. </exception>
	/// <exception cref="T:System.Security.SecurityException">The caller does not have the required permission. </exception>
	/// <exception cref="T:System.UnauthorizedAccessException">The <paramref name="access" /> requested is not permitted by the operating system for the specified file handle, such as when <paramref name="access" /> is Write or ReadWrite and the file handle is set for read-only access. </exception>
	[Obsolete("Use FileStream(SafeFileHandle handle, FileAccess access, int bufferSize) instead")]
	public FileStream(IntPtr handle, FileAccess access, bool ownsHandle, int bufferSize)
		: this(handle, access, ownsHandle, bufferSize, isAsync: false)
	{
	}

	/// <summary>Initializes a new instance of the <see cref="T:System.IO.FileStream" /> class for the specified file handle, with the specified read/write permission, FileStream instance ownership, buffer size, and synchronous or asynchronous state.</summary>
	/// <param name="handle">A file handle for the file that this FileStream object will encapsulate. </param>
	/// <param name="access">A constant that gets the <see cref="P:System.IO.FileStream.CanRead" /> and <see cref="P:System.IO.FileStream.CanWrite" /> properties of the FileStream object. </param>
	/// <param name="ownsHandle">true if the file handle will be owned by this FileStream instance; otherwise, false. </param>
	/// <param name="bufferSize">A positive <see cref="T:System.Int32" /> value greater than 0 indicating the buffer size. For <paramref name="bufferSize" /> values between one and eight, the actual buffer size is set to eight bytes.</param>
	/// <param name="isAsync">true if the handle was opened asynchronously (that is, in overlapped I/O mode); otherwise, false. </param>
	/// <exception cref="T:System.ArgumentOutOfRangeException">
	///   <paramref name="access" /> is less than FileAccess.Read or greater than FileAccess.ReadWrite or <paramref name="bufferSize" /> is less than or equal to 0. </exception>
	/// <exception cref="T:System.ArgumentException">The handle is invalid. </exception>
	/// <exception cref="T:System.IO.IOException">An I/O error occurs, such as a disk error.-or-The stream has been closed. </exception>
	/// <exception cref="T:System.Security.SecurityException">The caller does not have the required permission. </exception>
	/// <exception cref="T:System.UnauthorizedAccessException">The <paramref name="access" /> requested is not permitted by the operating system for the specified file handle, such as when <paramref name="access" /> is Write or ReadWrite and the file handle is set for read-only access. </exception>
	[Obsolete("Use FileStream(SafeFileHandle handle, FileAccess access, int bufferSize, bool isAsync) instead")]
	public FileStream(IntPtr handle, FileAccess access, bool ownsHandle, int bufferSize, bool isAsync)
		: this(handle, access, ownsHandle, bufferSize, isAsync, noBuffering: false)
	{
	}

	internal FileStream(IntPtr handle, FileAccess access, bool ownsHandle, int bufferSize, bool isAsync, bool noBuffering)
	{
		this.handle = MonoIO.InvalidHandle;
		if (handle == this.handle)
		{
			throw new ArgumentException("handle", Locale.GetText("Invalid."));
		}
		if (access < FileAccess.Read || access > FileAccess.ReadWrite)
		{
			throw new ArgumentOutOfRangeException("access");
		}
		MonoFileType fileType = MonoIO.GetFileType(handle, out var error);
		if (error != MonoIOError.ERROR_SUCCESS)
		{
			throw MonoIO.GetException(name, error);
		}
		switch (fileType)
		{
		case MonoFileType.Unknown:
			throw new IOException("Invalid handle.");
		case MonoFileType.Disk:
			canseek = true;
			break;
		default:
			canseek = false;
			break;
		}
		this.handle = handle;
		this.access = access;
		owner = ownsHandle;
		async = isAsync;
		anonymous = false;
		InitBuffer(bufferSize, noBuffering);
		if (canseek)
		{
			buf_start = MonoIO.Seek(handle, 0L, SeekOrigin.Current, out error);
			if (error != MonoIOError.ERROR_SUCCESS)
			{
				throw MonoIO.GetException(name, error);
			}
		}
		append_startpos = 0L;
	}

	/// <summary>Initializes a new instance of the <see cref="T:System.IO.FileStream" /> class with the specified path and creation mode.</summary>
	/// <param name="path">A relative or absolute path for the file that the current FileStream object will encapsulate. </param>
	/// <param name="mode">A constant that determines how to open or create the file. </param>
	/// <exception cref="T:System.ArgumentException">
	///   <paramref name="path" /> is an empty string (""), contains only white space, or contains one or more invalid characters. -or-<paramref name="path" /> refers to a non-file device, such as "con:", "com1:", "lpt1:", etc. in an NTFS environment.</exception>
	/// <exception cref="T:System.NotSupportedException">
	///   <paramref name="path" /> refers to a non-file device, such as "con:", "com1:", "lpt1:", etc. in a non-NTFS environment.</exception>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="path" /> is null. </exception>
	/// <exception cref="T:System.Security.SecurityException">The caller does not have the required permission. </exception>
	/// <exception cref="T:System.IO.FileNotFoundException">The file cannot be found, such as when <paramref name="mode" /> is FileMode.Truncate or FileMode.Open, and the file specified by <paramref name="path" /> does not exist. The file must already exist in these modes. </exception>
	/// <exception cref="T:System.IO.IOException">An I/O error occurs, such as specifying FileMode.CreateNew and the file specified by <paramref name="path" /> already exists.-or-The stream has been closed. </exception>
	/// <exception cref="T:System.IO.DirectoryNotFoundException">The specified path is invalid, such as being on an unmapped drive. </exception>
	/// <exception cref="T:System.IO.PathTooLongException">The specified path, file name, or both exceed the system-defined maximum length. For example, on Windows-based platforms, paths must be less than 248 characters, and file names must be less than 260 characters. </exception>
	/// <exception cref="T:System.ArgumentOutOfRangeException">
	///   <paramref name="mode" /> contains an invalid value. </exception>
	public FileStream(string path, FileMode mode)
		: this(path, mode, (mode != FileMode.Append) ? FileAccess.ReadWrite : FileAccess.Write, FileShare.Read, 8192, anonymous: false, FileOptions.None)
	{
	}

	/// <summary>Initializes a new instance of the <see cref="T:System.IO.FileStream" /> class with the specified path, creation mode, and read/write permission.</summary>
	/// <param name="path">A relative or absolute path for the file that the current FileStream object will encapsulate. </param>
	/// <param name="mode">A constant that determines how to open or create the file. </param>
	/// <param name="access">A constant that determines how the file can be accessed by the FileStream object. This gets the <see cref="P:System.IO.FileStream.CanRead" /> and <see cref="P:System.IO.FileStream.CanWrite" /> properties of the FileStream object. <see cref="P:System.IO.FileStream.CanSeek" /> is true if <paramref name="path" /> specifies a disk file. </param>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="path" /> is null. </exception>
	/// <exception cref="T:System.ArgumentException">
	///   <paramref name="path" /> is an empty string (""), contains only white space, or contains one or more invalid characters. -or-<paramref name="path" /> refers to a non-file device, such as "con:", "com1:", "lpt1:", etc. in an NTFS environment.</exception>
	/// <exception cref="T:System.NotSupportedException">
	///   <paramref name="path" /> refers to a non-file device, such as "con:", "com1:", "lpt1:", etc. in a non-NTFS environment.</exception>
	/// <exception cref="T:System.ArgumentException">
	///   <paramref name="path" /> is an empty string (""), contains only white space, or contains one or more invalid characters. </exception>
	/// <exception cref="T:System.IO.FileNotFoundException">The file cannot be found, such as when <paramref name="mode" /> is FileMode.Truncate or FileMode.Open, and the file specified by <paramref name="path" /> does not exist. The file must already exist in these modes. </exception>
	/// <exception cref="T:System.IO.IOException">An I/O error occurs, such as specifying FileMode.CreateNew and the file specified by <paramref name="path" /> already exists. -or-The stream has been closed.</exception>
	/// <exception cref="T:System.Security.SecurityException">The caller does not have the required permission. </exception>
	/// <exception cref="T:System.IO.DirectoryNotFoundException">The specified path is invalid, such as being on an unmapped drive. </exception>
	/// <exception cref="T:System.UnauthorizedAccessException">The <paramref name="access" /> requested is not permitted by the operating system for the specified <paramref name="path" />, such as when <paramref name="access" /> is Write or ReadWrite and the file or directory is set for read-only access. </exception>
	/// <exception cref="T:System.IO.PathTooLongException">The specified path, file name, or both exceed the system-defined maximum length. For example, on Windows-based platforms, paths must be less than 248 characters, and file names must be less than 260 characters. </exception>
	/// <exception cref="T:System.ArgumentOutOfRangeException">
	///   <paramref name="mode" /> contains an invalid value. </exception>
	public FileStream(string path, FileMode mode, FileAccess access)
		: this(path, mode, access, (access != FileAccess.Write) ? FileShare.Read : FileShare.None, 8192, isAsync: false, anonymous: false)
	{
	}

	/// <summary>Initializes a new instance of the <see cref="T:System.IO.FileStream" /> class with the specified path, creation mode, read/write permission, and sharing permission.</summary>
	/// <param name="path">A relative or absolute path for the file that the current FileStream object will encapsulate. </param>
	/// <param name="mode">A constant that determines how to open or create the file. </param>
	/// <param name="access">A constant that determines how the file can be accessed by the FileStream object. This gets the <see cref="P:System.IO.FileStream.CanRead" /> and <see cref="P:System.IO.FileStream.CanWrite" /> properties of the FileStream object. <see cref="P:System.IO.FileStream.CanSeek" /> is true if <paramref name="path" /> specifies a disk file. </param>
	/// <param name="share">A constant that determines how the file will be shared by processes. </param>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="path" /> is null. </exception>
	/// <exception cref="T:System.ArgumentException">
	///   <paramref name="path" /> is an empty string (""), contains only white space, or contains one or more invalid characters. -or-<paramref name="path" /> refers to a non-file device, such as "con:", "com1:", "lpt1:", etc. in an NTFS environment.</exception>
	/// <exception cref="T:System.NotSupportedException">
	///   <paramref name="path" /> refers to a non-file device, such as "con:", "com1:", "lpt1:", etc. in a non-NTFS environment.</exception>
	/// <exception cref="T:System.ArgumentException">
	///   <paramref name="path" /> is an empty string (""), contains only white space, or contains one or more invalid characters. </exception>
	/// <exception cref="T:System.IO.FileNotFoundException">The file cannot be found, such as when <paramref name="mode" /> is FileMode.Truncate or FileMode.Open, and the file specified by <paramref name="path" /> does not exist. The file must already exist in these modes. </exception>
	/// <exception cref="T:System.IO.IOException">An I/O error occurs, such as specifying FileMode.CreateNew and the file specified by <paramref name="path" /> already exists. -or-The system is running Windows 98 or Windows 98 Second Edition and <paramref name="share" /> is set to FileShare.Delete.-or-The stream has been closed.</exception>
	/// <exception cref="T:System.Security.SecurityException">The caller does not have the required permission. </exception>
	/// <exception cref="T:System.IO.DirectoryNotFoundException">The specified path is invalid, such as being on an unmapped drive. </exception>
	/// <exception cref="T:System.UnauthorizedAccessException">The <paramref name="access" /> requested is not permitted by the operating system for the specified <paramref name="path" />, such as when <paramref name="access" /> is Write or ReadWrite and the file or directory is set for read-only access. </exception>
	/// <exception cref="T:System.IO.PathTooLongException">The specified path, file name, or both exceed the system-defined maximum length. For example, on Windows-based platforms, paths must be less than 248 characters, and file names must be less than 260 characters. </exception>
	/// <exception cref="T:System.ArgumentOutOfRangeException">
	///   <paramref name="mode" /> contains an invalid value. </exception>
	public FileStream(string path, FileMode mode, FileAccess access, FileShare share)
		: this(path, mode, access, share, 8192, anonymous: false, FileOptions.None)
	{
	}

	/// <summary>Initializes a new instance of the <see cref="T:System.IO.FileStream" /> class with the specified path, creation mode, read/write and sharing permission, and buffer size.</summary>
	/// <param name="path">A relative or absolute path for the file that the current FileStream object will encapsulate. </param>
	/// <param name="mode">A constant that determines how to open or create the file. </param>
	/// <param name="access">A constant that determines how the file can be accessed by the FileStream object. This gets the <see cref="P:System.IO.FileStream.CanRead" /> and <see cref="P:System.IO.FileStream.CanWrite" /> properties of the FileStream object. <see cref="P:System.IO.FileStream.CanSeek" /> is true if <paramref name="path" /> specifies a disk file. </param>
	/// <param name="share">A constant that determines how the file will be shared by processes. </param>
	/// <param name="bufferSize">A positive <see cref="T:System.Int32" /> value greater than 0 indicating the buffer size. For <paramref name="bufferSize" /> values between one and eight, the actual buffer size is set to eight bytes. </param>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="path" /> is null. </exception>
	/// <exception cref="T:System.ArgumentException">
	///   <paramref name="path" /> is an empty string (""), contains only white space, or contains one or more invalid characters. -or-<paramref name="path" /> refers to a non-file device, such as "con:", "com1:", "lpt1:", etc. in an NTFS environment.</exception>
	/// <exception cref="T:System.NotSupportedException">
	///   <paramref name="path" /> refers to a non-file device, such as "con:", "com1:", "lpt1:", etc. in a non-NTFS environment.</exception>
	/// <exception cref="T:System.ArgumentException">
	///   <paramref name="path" /> is an empty string (""), contains only white space, or contains one or more invalid characters. </exception>
	/// <exception cref="T:System.ArgumentOutOfRangeException">
	///   <paramref name="bufferSize" /> is negative or zero.-or- <paramref name="mode" />, <paramref name="access" />, or <paramref name="share" /> contain an invalid value. </exception>
	/// <exception cref="T:System.IO.FileNotFoundException">The file cannot be found, such as when <paramref name="mode" /> is FileMode.Truncate or FileMode.Open, and the file specified by <paramref name="path" /> does not exist. The file must already exist in these modes. </exception>
	/// <exception cref="T:System.IO.IOException">An I/O error occurs, such as specifying FileMode.CreateNew and the file specified by <paramref name="path" /> already exists. -or-The system is running Windows 98 or Windows 98 Second Edition and <paramref name="share" /> is set to FileShare.Delete.-or-The stream has been closed.</exception>
	/// <exception cref="T:System.Security.SecurityException">The caller does not have the required permission. </exception>
	/// <exception cref="T:System.IO.DirectoryNotFoundException">The specified path is invalid, such as being on an unmapped drive. </exception>
	/// <exception cref="T:System.UnauthorizedAccessException">The <paramref name="access" /> requested is not permitted by the operating system for the specified <paramref name="path" />, such as when <paramref name="access" /> is Write or ReadWrite and the file or directory is set for read-only access. </exception>
	/// <exception cref="T:System.IO.PathTooLongException">The specified path, file name, or both exceed the system-defined maximum length. For example, on Windows-based platforms, paths must be less than 248 characters, and file names must be less than 260 characters. </exception>
	public FileStream(string path, FileMode mode, FileAccess access, FileShare share, int bufferSize)
		: this(path, mode, access, share, bufferSize, anonymous: false, FileOptions.None)
	{
	}

	/// <summary>Initializes a new instance of the <see cref="T:System.IO.FileStream" /> class with the specified path, creation mode, read/write and sharing permission, buffer size, and synchronous or asynchronous state.</summary>
	/// <param name="path">A relative or absolute path for the file that the current FileStream object will encapsulate. </param>
	/// <param name="mode">A constant that determines how to open or create the file. </param>
	/// <param name="access">A <see cref="T:System.IO.FileAccess" /> constant that determines how the file can be accessed by the FileStream object. This gets the <see cref="P:System.IO.FileStream.CanRead" /> and <see cref="P:System.IO.FileStream.CanWrite" /> properties of the FileStream object. <see cref="P:System.IO.FileStream.CanSeek" /> is true if <paramref name="path" /> specifies a disk file. </param>
	/// <param name="share">A constant that determines how the file will be shared by processes. </param>
	/// <param name="bufferSize">A positive <see cref="T:System.Int32" /> value greater than 0 indicating the buffer size. For <paramref name="bufferSize" /> values between one and eight, the actual buffer size is set to eight bytes. </param>
	/// <param name="useAsync">Specifies whether to use asynchronous I/O or synchronous I/O. However, note that the underlying operating system might not support asynchronous I/O, so when specifying true, the handle might be opened synchronously depending on the platform. When opened asynchronously, the <see cref="M:System.IO.FileStream.BeginRead(System.Byte[],System.Int32,System.Int32,System.AsyncCallback,System.Object)" /> and <see cref="M:System.IO.FileStream.BeginWrite(System.Byte[],System.Int32,System.Int32,System.AsyncCallback,System.Object)" /> methods perform better on large reads or writes, but they might be much slower for small reads or writes. If the application is designed to take advantage of asynchronous I/O, set the <paramref name="useAsync" /> parameter to true. Using asynchronous I/O correctly can speed up applications by as much as a factor of 10, but using it without redesigning the application for asynchronous I/O can decrease performance by as much as a factor of 10. </param>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="path" /> is null. </exception>
	/// <exception cref="T:System.ArgumentException">
	///   <paramref name="path" /> is an empty string (""), contains only white space, or contains one or more invalid characters. -or-<paramref name="path" /> refers to a non-file device, such as "con:", "com1:", "lpt1:", etc. in an NTFS environment.</exception>
	/// <exception cref="T:System.NotSupportedException">
	///   <paramref name="path" /> refers to a non-file device, such as "con:", "com1:", "lpt1:", etc. in a non-NTFS environment.</exception>
	/// <exception cref="T:System.ArgumentOutOfRangeException">
	///   <paramref name="bufferSize" /> is negative or zero.-or- <paramref name="mode" />, <paramref name="access" />, or <paramref name="share" /> contain an invalid value. </exception>
	/// <exception cref="T:System.IO.FileNotFoundException">The file cannot be found, such as when <paramref name="mode" /> is FileMode.Truncate or FileMode.Open, and the file specified by <paramref name="path" /> does not exist. The file must already exist in these modes. </exception>
	/// <exception cref="T:System.IO.IOException">An I/O error occurs, such as specifying FileMode.CreateNew and the file specified by <paramref name="path" /> already exists.-or- The system is running Windows 98 or Windows 98 Second Edition and <paramref name="share" /> is set to FileShare.Delete.-or-The stream has been closed.</exception>
	/// <exception cref="T:System.Security.SecurityException">The caller does not have the required permission. </exception>
	/// <exception cref="T:System.IO.DirectoryNotFoundException">The specified path is invalid, such as being on an unmapped drive. </exception>
	/// <exception cref="T:System.UnauthorizedAccessException">The <paramref name="access" /> requested is not permitted by the operating system for the specified <paramref name="path" />, such as when <paramref name="access" /> is Write or ReadWrite and the file or directory is set for read-only access. </exception>
	/// <exception cref="T:System.IO.PathTooLongException">The specified path, file name, or both exceed the system-defined maximum length. For example, on Windows-based platforms, paths must be less than 248 characters, and file names must be less than 260 characters. </exception>
	public FileStream(string path, FileMode mode, FileAccess access, FileShare share, int bufferSize, bool useAsync)
		: this(path, mode, access, share, bufferSize, useAsync, FileOptions.None)
	{
	}

	internal FileStream(string path, FileMode mode, FileAccess access, FileShare share, int bufferSize, bool isAsync, bool anonymous)
		: this(path, mode, access, share, bufferSize, anonymous, isAsync ? FileOptions.Asynchronous : FileOptions.None)
	{
	}

	internal FileStream(string path, FileMode mode, FileAccess access, FileShare share, int bufferSize, bool anonymous, FileOptions options)
	{
		if (path == null)
		{
			throw new ArgumentNullException("path");
		}
		if (path.Length == 0)
		{
			throw new ArgumentException("Path is empty");
		}
		share &= ~FileShare.Inheritable;
		if (bufferSize <= 0)
		{
			throw new ArgumentOutOfRangeException("bufferSize", "Positive number required.");
		}
		if (mode < FileMode.CreateNew || mode > FileMode.Append)
		{
			if (anonymous)
			{
				throw new ArgumentException("mode", "Enum value was out of legal range.");
			}
			throw new ArgumentOutOfRangeException("mode", "Enum value was out of legal range.");
		}
		if (access < FileAccess.Read || access > FileAccess.ReadWrite)
		{
			if (anonymous)
			{
				throw new IsolatedStorageException("Enum value for FileAccess was out of legal range.");
			}
			throw new ArgumentOutOfRangeException("access", "Enum value was out of legal range.");
		}
		if ((share < FileShare.None) || share > (FileShare.ReadWrite | FileShare.Delete))
		{
			if (anonymous)
			{
				throw new IsolatedStorageException("Enum value for FileShare was out of legal range.");
			}
			throw new ArgumentOutOfRangeException("share", "Enum value was out of legal range.");
		}
		if (path.IndexOfAny(Path.InvalidPathChars) != -1)
		{
			throw new ArgumentException("Name has invalid chars");
		}
		if (Directory.Exists(path))
		{
			string text = Locale.GetText("Access to the path '{0}' is denied.");
			throw new UnauthorizedAccessException(string.Format(text, GetSecureFileName(path, full: false)));
		}
		if (mode == FileMode.Append && (access & FileAccess.Read) == FileAccess.Read)
		{
			throw new ArgumentException("Append access can be requested only in write-only mode.");
		}
		if ((access & FileAccess.Write) == 0 && mode != FileMode.Open && mode != FileMode.OpenOrCreate)
		{
			string text2 = Locale.GetText("Combining FileMode: {0} with FileAccess: {1} is invalid.");
			throw new ArgumentException(string.Format(text2, access, mode));
		}
		string text3 = ((Path.DirectorySeparatorChar == '/' || path.IndexOf('/') < 0) ? Path.GetDirectoryName(path) : Path.GetDirectoryName(Path.GetFullPath(path)));
		if (text3.Length > 0)
		{
			string fullPath = Path.GetFullPath(text3);
			if (!Directory.Exists(fullPath))
			{
				string text4 = Locale.GetText("Could not find a part of the path \"{0}\".");
				throw new IsolatedStorageException(string.Format(text4, (!anonymous) ? Path.GetFullPath(path) : text3));
			}
		}
		if (access == FileAccess.Read && mode != FileMode.Create && mode != FileMode.OpenOrCreate && mode != FileMode.CreateNew && !File.Exists(path))
		{
			string text5 = Locale.GetText("Could not find file \"{0}\".");
			string secureFileName = GetSecureFileName(path);
			throw new IsolatedStorageException(string.Format(text5, secureFileName));
		}
		if (!anonymous)
		{
			name = path;
		}
		handle = MonoIO.Open(path, mode, access, share, options, out var error);
		if (handle == MonoIO.InvalidHandle)
		{
			throw MonoIO.GetException(GetSecureFileName(path), error);
		}
		this.access = access;
		owner = true;
		this.anonymous = anonymous;
		if (MonoIO.GetFileType(handle, out error) == MonoFileType.Disk)
		{
			canseek = true;
			async = (options & FileOptions.Asynchronous) != 0;
		}
		else
		{
			canseek = false;
			async = false;
		}
		if (access == FileAccess.Read && canseek && bufferSize == 8192)
		{
			long length = Length;
			if (bufferSize > length)
			{
				bufferSize = (int)((length >= 1000) ? length : 1000);
			}
		}
		InitBuffer(bufferSize, noBuffering: false);
		if (mode == FileMode.Append)
		{
			Seek(0L, SeekOrigin.End);
			append_startpos = Position;
		}
		else
		{
			append_startpos = 0L;
		}
	}

	/// <summary>Reads a byte from the file and advances the read position one byte.</summary>
	/// <returns>The byte, cast to an <see cref="T:System.Int32" />, or -1 if the end of the stream has been reached.</returns>
	/// <exception cref="T:System.NotSupportedException">The current stream does not support reading. </exception>
	/// <exception cref="T:System.ObjectDisposedException">The current stream is closed. </exception>
	/// <filterpriority>1</filterpriority>
	public override int ReadByte()
	{
		if (handle == MonoIO.InvalidHandle)
		{
			throw new ObjectDisposedException("Stream has been closed");
		}
		if (!CanRead)
		{
			throw new NotSupportedException("Stream does not support reading");
		}
		if (buf_size == 0)
		{
			if (ReadData(handle, buf, 0, 1) == 0)
			{
				return -1;
			}
			return buf[0];
		}
		if (buf_offset >= buf_length)
		{
			RefillBuffer();
			if (buf_length == 0)
			{
				return -1;
			}
		}
		return buf[buf_offset++];
	}

	/// <summary>Writes a byte to the current position in the file stream.</summary>
	/// <param name="value">A byte to write to the stream. </param>
	/// <exception cref="T:System.ObjectDisposedException">The stream is closed. </exception>
	/// <exception cref="T:System.NotSupportedException">The stream does not support writing. </exception>
	/// <filterpriority>1</filterpriority>
	public override void WriteByte(byte value)
	{
		if (handle == MonoIO.InvalidHandle)
		{
			throw new ObjectDisposedException("Stream has been closed");
		}
		if (!CanWrite)
		{
			throw new NotSupportedException("Stream does not support writing");
		}
		if (buf_offset == buf_size)
		{
			FlushBuffer();
		}
		if (buf_size == 0)
		{
			buf[0] = value;
			buf_dirty = true;
			buf_length = 1;
			FlushBuffer();
			return;
		}
		buf[buf_offset++] = value;
		if (buf_offset > buf_length)
		{
			buf_length = buf_offset;
		}
		buf_dirty = true;
	}

	/// <summary>Reads a block of bytes from the stream and writes the data in a given buffer.</summary>
	/// <returns>The total number of bytes read into the buffer. This might be less than the number of bytes requested if that number of bytes are not currently available, or zero if the end of the stream is reached.</returns>
	/// <param name="array">When this method returns, contains the specified byte array with the values between <paramref name="offset" /> and (<paramref name="offset" /> + <paramref name="count" /> - <paramref name="1)" /> replaced by the bytes read from the current source. </param>
	/// <param name="offset">The byte offset in <paramref name="array" /> at which the read bytes will be placed. </param>
	/// <param name="count">The maximum number of bytes to read. </param>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="array" /> is null. </exception>
	/// <exception cref="T:System.ArgumentOutOfRangeException">
	///   <paramref name="offset" /> or <paramref name="count" /> is negative. </exception>
	/// <exception cref="T:System.NotSupportedException">The stream does not support reading. </exception>
	/// <exception cref="T:System.IO.IOException">An I/O error occurs. </exception>
	/// <exception cref="T:System.ArgumentException">
	///   <paramref name="offset" /> and <paramref name="count" /> describe an invalid range in <paramref name="array" />. </exception>
	/// <exception cref="T:System.ObjectDisposedException">Methods were called after the stream was closed. </exception>
	/// <filterpriority>1</filterpriority>
	public override int Read([In][Out] byte[] array, int offset, int count)
	{
		if (handle == MonoIO.InvalidHandle)
		{
			throw new ObjectDisposedException("Stream has been closed");
		}
		if (array == null)
		{
			throw new ArgumentNullException("array");
		}
		if (!CanRead)
		{
			throw new NotSupportedException("Stream does not support reading");
		}
		int num = array.Length;
		if (offset < 0)
		{
			throw new ArgumentOutOfRangeException("offset", "< 0");
		}
		if (count < 0)
		{
			throw new ArgumentOutOfRangeException("count", "< 0");
		}
		if (offset > num)
		{
			throw new ArgumentException("destination offset is beyond array size");
		}
		if (offset > num - count)
		{
			throw new ArgumentException("Reading would overrun buffer");
		}
		if (async)
		{
			IAsyncResult asyncResult = BeginRead(array, offset, count, null, null);
			return EndRead(asyncResult);
		}
		return ReadInternal(array, offset, count);
	}

	private int ReadInternal(byte[] dest, int offset, int count)
	{
		int num = 0;
		int num2 = ReadSegment(dest, offset, count);
		num += num2;
		count -= num2;
		if (count == 0)
		{
			return num;
		}
		if (count > buf_size)
		{
			FlushBuffer();
			num2 = ReadData(handle, dest, offset + num, count);
			buf_start += num2;
		}
		else
		{
			RefillBuffer();
			num2 = ReadSegment(dest, offset + num, count);
		}
		return num + num2;
	}

	/// <summary>Begins an asynchronous read.</summary>
	/// <returns>An object that references the asynchronous read.</returns>
	/// <param name="array">The buffer to read data into. </param>
	/// <param name="offset">The byte offset in <paramref name="array" /> at which to begin reading. </param>
	/// <param name="numBytes">The maximum number of bytes to read. </param>
	/// <param name="userCallback">The method to be called when the asynchronous read operation is completed. </param>
	/// <param name="stateObject">A user-provided object that distinguishes this particular asynchronous read request from other requests. </param>
	/// <exception cref="T:System.ArgumentException">The array length minus <paramref name="offset" /> is less than <paramref name="numBytes" />. </exception>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="array" /> is null. </exception>
	/// <exception cref="T:System.ArgumentOutOfRangeException">
	///   <paramref name="offset" /> or <paramref name="numBytes" /> is negative. </exception>
	/// <exception cref="T:System.IO.IOException">An asynchronous read was attempted past the end of the file. </exception>
	/// <filterpriority>2</filterpriority>
	public override IAsyncResult BeginRead(byte[] array, int offset, int numBytes, AsyncCallback userCallback, object stateObject)
	{
		if (handle == MonoIO.InvalidHandle)
		{
			throw new ObjectDisposedException("Stream has been closed");
		}
		if (!CanRead)
		{
			throw new NotSupportedException("This stream does not support reading");
		}
		if (array == null)
		{
			throw new ArgumentNullException("array");
		}
		if (numBytes < 0)
		{
			throw new ArgumentOutOfRangeException("numBytes", "Must be >= 0");
		}
		if (offset < 0)
		{
			throw new ArgumentOutOfRangeException("offset", "Must be >= 0");
		}
		if (numBytes > array.Length - offset)
		{
			throw new ArgumentException("Buffer too small. numBytes/offset wrong.");
		}
		if (!async)
		{
			return base.BeginRead(array, offset, numBytes, userCallback, stateObject);
		}
		ReadDelegate readDelegate = ReadInternal;
		return readDelegate.BeginInvoke(array, offset, numBytes, userCallback, stateObject);
	}

	/// <summary>Waits for the pending asynchronous read to complete.</summary>
	/// <returns>The number of bytes read from the stream, between 0 and the number of bytes you requested. Streams only return 0 at the end of the stream, otherwise, they should block until at least 1 byte is available.</returns>
	/// <param name="asyncResult">The reference to the pending asynchronous request to wait for. </param>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="asyncResult" /> is null. </exception>
	/// <exception cref="T:System.ArgumentException">This <see cref="T:System.IAsyncResult" /> object was not created by calling <see cref="M:System.IO.FileStream.BeginRead(System.Byte[],System.Int32,System.Int32,System.AsyncCallback,System.Object)" /> on this class. </exception>
	/// <exception cref="T:System.InvalidOperationException">
	///   <see cref="M:System.IO.FileStream.EndRead(System.IAsyncResult)" /> is called multiple times. </exception>
	/// <exception cref="T:System.IO.IOException">The stream is closed or an internal error has occurred.</exception>
	/// <filterpriority>2</filterpriority>
	public override int EndRead(IAsyncResult asyncResult)
	{
		if (asyncResult == null)
		{
			throw new ArgumentNullException("asyncResult");
		}
		if (!async)
		{
			return base.EndRead(asyncResult);
		}
		if (!(asyncResult is AsyncResult asyncResult2))
		{
			throw new ArgumentException("Invalid IAsyncResult", "asyncResult");
		}
		if (!(asyncResult2.AsyncDelegate is ReadDelegate readDelegate))
		{
			throw new ArgumentException("Invalid IAsyncResult", "asyncResult");
		}
		return readDelegate.EndInvoke(asyncResult);
	}

	/// <summary>Writes a block of bytes to this stream using data from a buffer.</summary>
	/// <param name="array">The buffer containing data to write to the stream.</param>
	/// <param name="offset">The zero-based byte offset in <paramref name="array" /> at which to begin copying bytes to the current stream. </param>
	/// <param name="count">The number of bytes to be written to the current stream. </param>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="array" /> is null. </exception>
	/// <exception cref="T:System.ArgumentException">
	///   <paramref name="offset" /> and <paramref name="count" /> describe an invalid range in <paramref name="array" />. </exception>
	/// <exception cref="T:System.ArgumentOutOfRangeException">
	///   <paramref name="offset" /> or <paramref name="count" /> is negative. </exception>
	/// <exception cref="T:System.IO.IOException">An I/O error occurs. - or -Another thread may have caused an unexpected change in the position of the operating system's file handle. </exception>
	/// <exception cref="T:System.ObjectDisposedException">The stream is closed. </exception>
	/// <exception cref="T:System.NotSupportedException">The current stream instance does not support writing. </exception>
	/// <filterpriority>1</filterpriority>
	public override void Write(byte[] array, int offset, int count)
	{
		if (handle == MonoIO.InvalidHandle)
		{
			throw new ObjectDisposedException("Stream has been closed");
		}
		if (array == null)
		{
			throw new ArgumentNullException("array");
		}
		if (offset < 0)
		{
			throw new ArgumentOutOfRangeException("offset", "< 0");
		}
		if (count < 0)
		{
			throw new ArgumentOutOfRangeException("count", "< 0");
		}
		if (offset > array.Length - count)
		{
			throw new ArgumentException("Reading would overrun buffer");
		}
		if (!CanWrite)
		{
			throw new NotSupportedException("Stream does not support writing");
		}
		if (async)
		{
			IAsyncResult asyncResult = BeginWrite(array, offset, count, null, null);
			EndWrite(asyncResult);
		}
		else
		{
			WriteInternal(array, offset, count);
		}
	}

	private void WriteInternal(byte[] src, int offset, int count)
	{
		if (count > buf_size)
		{
			FlushBuffer();
			int num = count;
			while (num > 0)
			{
				int num2 = MonoIO.Write(handle, src, offset, num, out var error);
				if (error != MonoIOError.ERROR_SUCCESS)
				{
					throw MonoIO.GetException(GetSecureFileName(name), error);
				}
				num -= num2;
				offset += num2;
			}
			buf_start += count;
			return;
		}
		int num3 = 0;
		while (count > 0)
		{
			int num4 = WriteSegment(src, offset + num3, count);
			num3 += num4;
			count -= num4;
			if (count == 0)
			{
				break;
			}
			FlushBuffer();
		}
	}

	/// <summary>Begins an asynchronous write.</summary>
	/// <returns>An object that references the asynchronous write.</returns>
	/// <param name="array">The buffer containing data to write to the current stream.</param>
	/// <param name="offset">The zero-based byte offset in <paramref name="array" /> at which to begin copying bytes to the current stream.</param>
	/// <param name="numBytes">The maximum number of bytes to write. </param>
	/// <param name="userCallback">The method to be called when the asynchronous write operation is completed. </param>
	/// <param name="stateObject">A user-provided object that distinguishes this particular asynchronous write request from other requests. </param>
	/// <exception cref="T:System.ArgumentException">
	///   <paramref name="array" /> length minus <paramref name="offset" /> is less than <paramref name="numBytes" />. </exception>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="array" /> is null. </exception>
	/// <exception cref="T:System.ArgumentOutOfRangeException">
	///   <paramref name="offset" /> or <paramref name="numBytes" /> is negative. </exception>
	/// <exception cref="T:System.NotSupportedException">The stream does not support writing. </exception>
	/// <exception cref="T:System.ObjectDisposedException">The stream is closed. </exception>
	/// <exception cref="T:System.IO.IOException">An I/O error occurs. </exception>
	/// <filterpriority>2</filterpriority>
	public override IAsyncResult BeginWrite(byte[] array, int offset, int numBytes, AsyncCallback userCallback, object stateObject)
	{
		if (handle == MonoIO.InvalidHandle)
		{
			throw new ObjectDisposedException("Stream has been closed");
		}
		if (!CanWrite)
		{
			throw new NotSupportedException("This stream does not support writing");
		}
		if (array == null)
		{
			throw new ArgumentNullException("array");
		}
		if (numBytes < 0)
		{
			throw new ArgumentOutOfRangeException("numBytes", "Must be >= 0");
		}
		if (offset < 0)
		{
			throw new ArgumentOutOfRangeException("offset", "Must be >= 0");
		}
		if (numBytes > array.Length - offset)
		{
			throw new ArgumentException("array too small. numBytes/offset wrong.");
		}
		if (!async)
		{
			return base.BeginWrite(array, offset, numBytes, userCallback, stateObject);
		}
		FileStreamAsyncResult fileStreamAsyncResult = new FileStreamAsyncResult(userCallback, stateObject);
		fileStreamAsyncResult.BytesRead = -1;
		fileStreamAsyncResult.Count = numBytes;
		fileStreamAsyncResult.OriginalCount = numBytes;
		if (buf_dirty)
		{
			MemoryStream memoryStream = new MemoryStream();
			FlushBuffer(memoryStream);
			memoryStream.Write(array, offset, numBytes);
			offset = 0;
			numBytes = (int)memoryStream.Length;
		}
		WriteDelegate writeDelegate = WriteInternal;
		return writeDelegate.BeginInvoke(array, offset, numBytes, userCallback, stateObject);
	}

	/// <summary>Ends an asynchronous write, blocking until the I/O operation has completed.</summary>
	/// <param name="asyncResult">The pending asynchronous I/O request. </param>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="asyncResult" /> is null. </exception>
	/// <exception cref="T:System.ArgumentException">This <see cref="T:System.IAsyncResult" /> object was not created by calling <see cref="M:System.IO.Stream.BeginWrite(System.Byte[],System.Int32,System.Int32,System.AsyncCallback,System.Object)" /> on this class. </exception>
	/// <exception cref="T:System.InvalidOperationException">
	///   <see cref="M:System.IO.FileStream.EndWrite(System.IAsyncResult)" /> is called multiple times. </exception>
	/// <exception cref="T:System.IO.IOException">The stream is closed or an internal error has occurred.</exception>
	/// <filterpriority>2</filterpriority>
	public override void EndWrite(IAsyncResult asyncResult)
	{
		if (asyncResult == null)
		{
			throw new ArgumentNullException("asyncResult");
		}
		if (!async)
		{
			base.EndWrite(asyncResult);
			return;
		}
		if (!(asyncResult is AsyncResult asyncResult2))
		{
			throw new ArgumentException("Invalid IAsyncResult", "asyncResult");
		}
		if (!(asyncResult2.AsyncDelegate is WriteDelegate writeDelegate))
		{
			throw new ArgumentException("Invalid IAsyncResult", "asyncResult");
		}
		writeDelegate.EndInvoke(asyncResult);
	}

	/// <summary>Sets the current position of this stream to the given value.</summary>
	/// <returns>The new position in the stream.</returns>
	/// <param name="offset">The point relative to <paramref name="origin" /> from which to begin seeking. </param>
	/// <param name="origin">Specifies the beginning, the end, or the current position as a reference point for <paramref name="origin" />, using a value of type <see cref="T:System.IO.SeekOrigin" />. </param>
	/// <exception cref="T:System.IO.IOException">An I/O error occurs. </exception>
	/// <exception cref="T:System.NotSupportedException">The stream does not support seeking, such as if the FileStream is constructed from a pipe or console output. </exception>
	/// <exception cref="T:System.ArgumentException">Attempted seeking before the beginning of the stream. </exception>
	/// <exception cref="T:System.ObjectDisposedException">Methods were called after the stream was closed. </exception>
	/// <filterpriority>1</filterpriority>
	public override long Seek(long offset, SeekOrigin origin)
	{
		if (handle == MonoIO.InvalidHandle)
		{
			throw new ObjectDisposedException("Stream has been closed");
		}
		if (!CanSeek)
		{
			throw new NotSupportedException("The stream does not support seeking");
		}
		long num = origin switch
		{
			SeekOrigin.End => Length + offset, 
			SeekOrigin.Current => Position + offset, 
			SeekOrigin.Begin => offset, 
			_ => throw new ArgumentException("origin", "Invalid SeekOrigin"), 
		};
		if (num < 0)
		{
			throw new IOException("Attempted to Seek before the beginning of the stream");
		}
		if (num < append_startpos)
		{
			throw new IOException("Can't seek back over pre-existing data in append mode");
		}
		FlushBuffer();
		buf_start = MonoIO.Seek(handle, num, SeekOrigin.Begin, out var error);
		if (error != MonoIOError.ERROR_SUCCESS)
		{
			throw MonoIO.GetException(GetSecureFileName(name), error);
		}
		return buf_start;
	}

	/// <summary>Sets the length of this stream to the given value.</summary>
	/// <param name="value">The new length of the stream. </param>
	/// <exception cref="T:System.IO.IOException">An I/O error has occurred. </exception>
	/// <exception cref="T:System.NotSupportedException">The stream does not support both writing and seeking. </exception>
	/// <exception cref="T:System.ArgumentOutOfRangeException">Attempted to set the <paramref name="value" /> parameter to less than 0. </exception>
	/// <filterpriority>2</filterpriority>
	public override void SetLength(long value)
	{
		if (handle == MonoIO.InvalidHandle)
		{
			throw new ObjectDisposedException("Stream has been closed");
		}
		if (!CanSeek)
		{
			throw new NotSupportedException("The stream does not support seeking");
		}
		if (!CanWrite)
		{
			throw new NotSupportedException("The stream does not support writing");
		}
		if (value < 0)
		{
			throw new ArgumentOutOfRangeException("value is less than 0");
		}
		Flush();
		MonoIO.SetLength(handle, value, out var error);
		if (error != MonoIOError.ERROR_SUCCESS)
		{
			throw MonoIO.GetException(GetSecureFileName(name), error);
		}
		if (Position > value)
		{
			Position = value;
		}
	}

	/// <summary>Clears all buffers for this stream and causes any buffered data to be written to the file system.</summary>
	/// <exception cref="T:System.IO.IOException">An I/O error occurs. </exception>
	/// <exception cref="T:System.ObjectDisposedException">The stream is closed. </exception>
	/// <filterpriority>1</filterpriority>
	public override void Flush()
	{
		if (handle == MonoIO.InvalidHandle)
		{
			throw new ObjectDisposedException("Stream has been closed");
		}
		FlushBuffer();
	}

	/// <summary>Prevents other processes from changing the <see cref="T:System.IO.FileStream" />.</summary>
	/// <param name="position">The beginning of the range to lock. The value of this parameter must be equal to or greater than zero (0). </param>
	/// <param name="length">The range to be locked. </param>
	/// <exception cref="T:System.ArgumentOutOfRangeException">
	///   <paramref name="position" /> or <paramref name="length" /> is negative. </exception>
	/// <exception cref="T:System.ObjectDisposedException">The file is closed. </exception>
	/// <exception cref="T:System.IO.IOException">The process cannot access the file because another process has locked a portion of the file.</exception>
	/// <filterpriority>2</filterpriority>
	public virtual void Lock(long position, long length)
	{
		if (handle == MonoIO.InvalidHandle)
		{
			throw new ObjectDisposedException("Stream has been closed");
		}
		if (position < 0)
		{
			throw new ArgumentOutOfRangeException("position must not be negative");
		}
		if (length < 0)
		{
			throw new ArgumentOutOfRangeException("length must not be negative");
		}
		if (handle == MonoIO.InvalidHandle)
		{
			throw new ObjectDisposedException("Stream has been closed");
		}
		MonoIO.Lock(handle, position, length, out var error);
		if (error != MonoIOError.ERROR_SUCCESS)
		{
			throw MonoIO.GetException(GetSecureFileName(name), error);
		}
	}

	/// <summary>Allows access by other processes to all or part of a file that was previously locked.</summary>
	/// <param name="position">The beginning of the range to unlock. </param>
	/// <param name="length">The range to be unlocked. </param>
	/// <exception cref="T:System.ArgumentOutOfRangeException">
	///   <paramref name="position" /> or <paramref name="length" /> is negative. </exception>
	/// <filterpriority>2</filterpriority>
	public virtual void Unlock(long position, long length)
	{
		if (handle == MonoIO.InvalidHandle)
		{
			throw new ObjectDisposedException("Stream has been closed");
		}
		if (position < 0)
		{
			throw new ArgumentOutOfRangeException("position must not be negative");
		}
		if (length < 0)
		{
			throw new ArgumentOutOfRangeException("length must not be negative");
		}
		MonoIO.Unlock(handle, position, length, out var error);
		if (error != MonoIOError.ERROR_SUCCESS)
		{
			throw MonoIO.GetException(GetSecureFileName(name), error);
		}
	}

	/// <summary>Ensures that resources are freed and other cleanup operations are performed when the garbage collector reclaims the FileStream.</summary>
	~FileStream()
	{
		Dispose(disposing: false);
	}

	/// <summary>Releases the unmanaged resources used by the <see cref="T:System.IO.FileStream" /> and optionally releases the managed resources.</summary>
	/// <param name="disposing">true to release both managed and unmanaged resources; false to release only unmanaged resources. </param>
	protected override void Dispose(bool disposing)
	{
		Exception ex = null;
		if (handle != MonoIO.InvalidHandle)
		{
			try
			{
				FlushBuffer();
			}
			catch (Exception ex2)
			{
				ex = ex2;
			}
			if (owner)
			{
				MonoIO.Close(handle, out var error);
				if (error != MonoIOError.ERROR_SUCCESS)
				{
					throw MonoIO.GetException(GetSecureFileName(name), error);
				}
				handle = MonoIO.InvalidHandle;
			}
		}
		canseek = false;
		access = (FileAccess)0;
		if (disposing)
		{
			buf = null;
		}
		if (disposing)
		{
			GC.SuppressFinalize(this);
		}
		if (ex != null)
		{
			throw ex;
		}
	}

	private int ReadSegment(byte[] dest, int dest_offset, int count)
	{
		if (count > buf_length - buf_offset)
		{
			count = buf_length - buf_offset;
		}
		if (count > 0)
		{
			Buffer.BlockCopy(buf, buf_offset, dest, dest_offset, count);
			buf_offset += count;
		}
		return count;
	}

	private int WriteSegment(byte[] src, int src_offset, int count)
	{
		if (count > buf_size - buf_offset)
		{
			count = buf_size - buf_offset;
		}
		if (count > 0)
		{
			Buffer.BlockCopy(src, src_offset, buf, buf_offset, count);
			buf_offset += count;
			if (buf_offset > buf_length)
			{
				buf_length = buf_offset;
			}
			buf_dirty = true;
		}
		return count;
	}

	private void FlushBuffer(Stream st)
	{
		if (buf_dirty)
		{
			MonoIOError error;
			if (CanSeek)
			{
				MonoIO.Seek(handle, buf_start, SeekOrigin.Begin, out error);
				if (error != MonoIOError.ERROR_SUCCESS)
				{
					throw MonoIO.GetException(GetSecureFileName(name), error);
				}
			}
			if (st == null)
			{
				MonoIO.Write(handle, buf, 0, buf_length, out error);
				if (error != MonoIOError.ERROR_SUCCESS)
				{
					throw MonoIO.GetException(GetSecureFileName(name), error);
				}
			}
			else
			{
				st.Write(buf, 0, buf_length);
			}
		}
		buf_start += buf_offset;
		buf_offset = (buf_length = 0);
		buf_dirty = false;
	}

	private void FlushBuffer()
	{
		FlushBuffer(null);
	}

	private void FlushBufferIfDirty()
	{
		if (buf_dirty)
		{
			FlushBuffer(null);
		}
	}

	private void RefillBuffer()
	{
		FlushBuffer(null);
		buf_length = ReadData(handle, buf, 0, buf_size);
	}

	private int ReadData(IntPtr handle, byte[] buf, int offset, int count)
	{
		int num = 0;
		num = MonoIO.Read(handle, buf, offset, count, out var error);
		switch (error)
		{
		case MonoIOError.ERROR_BROKEN_PIPE:
			num = 0;
			break;
		default:
			throw MonoIO.GetException(GetSecureFileName(name), error);
		case MonoIOError.ERROR_SUCCESS:
			break;
		}
		if (num == -1)
		{
			throw new IOException();
		}
		return num;
	}

	private void InitBuffer(int size, bool noBuffering)
	{
		if (noBuffering)
		{
			size = 0;
			buf = new byte[1];
		}
		else
		{
			if (size <= 0)
			{
				throw new ArgumentOutOfRangeException("bufferSize", "Positive number required.");
			}
			if (size < 8)
			{
				size = 8;
			}
			buf = new byte[size];
		}
		buf_size = size;
		buf_start = 0L;
		buf_offset = (buf_length = 0);
		buf_dirty = false;
	}

	private string GetSecureFileName(string filename)
	{
		return (!anonymous) ? Path.GetFullPath(filename) : Path.GetFileName(filename);
	}

	private string GetSecureFileName(string filename, bool full)
	{
		return anonymous ? Path.GetFileName(filename) : ((!full) ? filename : Path.GetFullPath(filename));
	}
}
