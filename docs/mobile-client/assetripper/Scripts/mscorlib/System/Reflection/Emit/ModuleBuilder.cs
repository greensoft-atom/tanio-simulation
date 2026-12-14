using System.Collections;
using System.Diagnostics.SymbolStore;
using System.Globalization;
using System.IO;
using System.Resources;
using System.Runtime.CompilerServices;
using System.Runtime.InteropServices;

namespace System.Reflection.Emit;

/// <summary>Defines and represents a module in a dynamic assembly.</summary>
[ComVisible(true)]
[ComDefaultInterface(typeof(_ModuleBuilder))]
[ClassInterface(ClassInterfaceType.None)]
public class ModuleBuilder : Module, _ModuleBuilder
{
	private UIntPtr dynamic_image;

	private int num_types;

	private TypeBuilder[] types;

	private CustomAttributeBuilder[] cattrs;

	private byte[] guid;

	private int table_idx;

	internal AssemblyBuilder assemblyb;

	private MethodBuilder[] global_methods;

	private FieldBuilder[] global_fields;

	private bool is_main;

	private MonoResource[] resources;

	private TypeBuilder global_type;

	private Type global_type_created;

	private Hashtable name_cache;

	private Hashtable us_string_cache = new Hashtable();

	private int[] table_indexes;

	private bool transient;

	private ModuleBuilderTokenGenerator token_gen;

	private Hashtable resource_writers;

	private ISymbolWriter symbolWriter;

	private static readonly char[] type_modifiers = new char[3] { '&', '[', '*' };

	/// <summary>Gets a String representing the fully-qualified name and path to this module.</summary>
	/// <returns>The fully-qualified module name.</returns>
	/// <PermissionSet>
	///   <IPermission class="System.Security.Permissions.FileIOPermission, mscorlib, Version=2.0.3600.0, Culture=neutral, PublicKeyToken=b77a5c561934e089" version="1" Unrestricted="true" />
	/// </PermissionSet>
	public override string FullyQualifiedName => fqname;

	internal string FileName => fqname;

	internal bool IsMain
	{
		set
		{
			is_main = value;
		}
	}

	internal ModuleBuilder(AssemblyBuilder assb, string name, string fullyqname, bool emitSymbolInfo, bool transient)
	{
		base.name = (scopename = name);
		fqname = fullyqname;
		base.assembly = (assemblyb = assb);
		this.transient = transient;
		guid = Guid.FastNewGuidArray();
		table_idx = get_next_table_index(this, 0, inc: true);
		name_cache = new Hashtable();
		basic_init(this);
		CreateGlobalType();
		if (assb.IsRun)
		{
			TypeBuilder typeBuilder = new TypeBuilder(this, TypeAttributes.Abstract, 16777215);
			Type ab = typeBuilder.CreateType();
			set_wrappers_type(this, ab);
		}
		if (emitSymbolInfo)
		{
			Assembly assembly = Assembly.LoadWithPartialName("Mono.CompilerServices.SymbolWriter");
			if (assembly == null)
			{
				throw new ExecutionEngineException("The assembly for default symbol writer cannot be loaded");
			}
			Type type = assembly.GetType("Mono.CompilerServices.SymbolWriter.SymbolWriterImpl");
			if (type == null)
			{
				throw new ExecutionEngineException("The type that implements the default symbol writer interface cannot be found");
			}
			symbolWriter = (ISymbolWriter)Activator.CreateInstance(type, this);
			string text = fqname;
			if (assemblyb.AssemblyDir != null)
			{
				text = Path.Combine(assemblyb.AssemblyDir, text);
			}
			symbolWriter.Initialize(IntPtr.Zero, text, fFullBuild: true);
		}
	}

	/// <summary>Maps a set of names to a corresponding set of dispatch identifiers.</summary>
	/// <param name="riid">Reserved for future use. Must be IID_NULL.</param>
	/// <param name="rgszNames">Passed-in array of names to be mapped.</param>
	/// <param name="cNames">Count of the names to be mapped.</param>
	/// <param name="lcid">The locale context in which to interpret the names.</param>
	/// <param name="rgDispId">Caller-allocated array which receives the IDs corresponding to the names.</param>
	/// <exception cref="T:System.NotImplementedException">The method is called late-bound using the COM IDispatch interface.</exception>
	void _ModuleBuilder.GetIDsOfNames([In] ref Guid riid, IntPtr rgszNames, uint cNames, uint lcid, IntPtr rgDispId)
	{
		throw new NotImplementedException();
	}

	/// <summary>Retrieves the type information for an object, which can then be used to get the type information for an interface.</summary>
	/// <param name="iTInfo">The type information to return.</param>
	/// <param name="lcid">The locale identifier for the type information.</param>
	/// <param name="ppTInfo">Receives a pointer to the requested type information object.</param>
	/// <exception cref="T:System.NotImplementedException">The method is called late-bound using the COM IDispatch interface.</exception>
	void _ModuleBuilder.GetTypeInfo(uint iTInfo, uint lcid, IntPtr ppTInfo)
	{
		throw new NotImplementedException();
	}

	/// <summary>Retrieves the number of type information interfaces that an object provides (either 0 or 1).</summary>
	/// <param name="pcTInfo">Points to a location that receives the number of type information interfaces provided by the object.</param>
	/// <exception cref="T:System.NotImplementedException">The method is called late-bound using the COM IDispatch interface.</exception>
	void _ModuleBuilder.GetTypeInfoCount(out uint pcTInfo)
	{
		throw new NotImplementedException();
	}

	/// <summary>Provides access to properties and methods exposed by an object.</summary>
	/// <param name="dispIdMember">Identifies the member.</param>
	/// <param name="riid">Reserved for future use. Must be IID_NULL.</param>
	/// <param name="lcid">The locale context in which to interpret arguments.</param>
	/// <param name="wFlags">Flags describing the context of the call.</param>
	/// <param name="pDispParams">Pointer to a structure containing an array of arguments, an array of argument DISPIDs for named arguments, and counts for the number of elements in the arrays.</param>
	/// <param name="pVarResult">Pointer to the location where the result is to be stored.</param>
	/// <param name="pExcepInfo">Pointer to a structure that contains exception information.</param>
	/// <param name="puArgErr">The index of the first argument that has an error.</param>
	/// <exception cref="T:System.NotImplementedException">The method is called late-bound using the COM IDispatch interface.</exception>
	void _ModuleBuilder.Invoke(uint dispIdMember, [In] ref Guid riid, uint lcid, short wFlags, IntPtr pDispParams, IntPtr pVarResult, IntPtr pExcepInfo, IntPtr puArgErr)
	{
		throw new NotImplementedException();
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	private static extern void basic_init(ModuleBuilder ab);

	[MethodImpl(MethodImplOptions.InternalCall)]
	private static extern void set_wrappers_type(ModuleBuilder mb, Type ab);

	/// <summary>Checks if this dynamic module is transient.</summary>
	/// <returns>Returns true if this dynamic module is transient; otherwise, false.</returns>
	public bool IsTransient()
	{
		return transient;
	}

	/// <summary>Completes the global function definitions and global data definitions for this dynamic module.</summary>
	/// <exception cref="T:System.InvalidOperationException">This method was called previously. </exception>
	public void CreateGlobalFunctions()
	{
		if (global_type_created != null)
		{
			throw new InvalidOperationException("global methods already created");
		}
		if (global_type != null)
		{
			global_type_created = global_type.CreateType();
		}
	}

	/// <summary>Defines an initialized data field in the .sdata section of the portable executable (PE) file.</summary>
	/// <returns>A field to reference the data.</returns>
	/// <param name="name">The name used to refer to the data. <paramref name="name" /> cannot contain embedded nulls. </param>
	/// <param name="data">The blob of data. </param>
	/// <param name="attributes">The attributes for the field. The default is Static. </param>
	/// <exception cref="T:System.ArgumentException">The length of <paramref name="name" /> is zero.-or- The size of <paramref name="data" /> is less than or equal to zero or greater than or equal to 0x3f0000. </exception>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="name" /> or <paramref name="data" /> is null. </exception>
	/// <exception cref="T:System.InvalidOperationException">
	///   <see cref="M:System.Reflection.Emit.ModuleBuilder.CreateGlobalFunctions" /> has been previously called. </exception>
	public FieldBuilder DefineInitializedData(string name, byte[] data, FieldAttributes attributes)
	{
		if (data == null)
		{
			throw new ArgumentNullException("data");
		}
		FieldBuilder fieldBuilder = DefineUninitializedData(name, data.Length, attributes | FieldAttributes.HasFieldRVA);
		fieldBuilder.SetRVAData(data);
		return fieldBuilder;
	}

	/// <summary>Defines an uninitialized data field in the .sdata section of the portable executable (PE) file.</summary>
	/// <returns>A field to reference the data.</returns>
	/// <param name="name">The name used to refer to the data. <paramref name="name" /> cannot contain embedded nulls. </param>
	/// <param name="size">The size of the data field. </param>
	/// <param name="attributes">The attributes for the field. </param>
	/// <exception cref="T:System.ArgumentException">The length of <paramref name="name" /> is zero.-or- <paramref name="size" /> is less than or equal to zero or greater than or equal to 0x003f0000. </exception>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="name" /> is null. </exception>
	/// <exception cref="T:System.InvalidOperationException">
	///   <see cref="M:System.Reflection.Emit.ModuleBuilder.CreateGlobalFunctions" /> has been previously called. </exception>
	public FieldBuilder DefineUninitializedData(string name, int size, FieldAttributes attributes)
	{
		if (name == null)
		{
			throw new ArgumentNullException("name");
		}
		if (global_type_created != null)
		{
			throw new InvalidOperationException("global fields already created");
		}
		if (size <= 0 || size > 4128768)
		{
			throw new ArgumentException("size", "Data size must be > 0 and < 0x3f0000");
		}
		CreateGlobalType();
		string className = "$ArrayType$" + size;
		Type type = GetType(className, throwOnError: false, ignoreCase: false);
		if (type == null)
		{
			TypeBuilder typeBuilder = DefineType(className, TypeAttributes.Public | TypeAttributes.ExplicitLayout | TypeAttributes.Sealed, assemblyb.corlib_value_type, null, PackingSize.Size1, size);
			typeBuilder.CreateType();
			type = typeBuilder;
		}
		FieldBuilder fieldBuilder = global_type.DefineField(name, type, attributes | FieldAttributes.Static);
		if (global_fields != null)
		{
			FieldBuilder[] array = new FieldBuilder[global_fields.Length + 1];
			Array.Copy(global_fields, array, global_fields.Length);
			array[global_fields.Length] = fieldBuilder;
			global_fields = array;
		}
		else
		{
			global_fields = new FieldBuilder[1];
			global_fields[0] = fieldBuilder;
		}
		return fieldBuilder;
	}

	private void addGlobalMethod(MethodBuilder mb)
	{
		if (global_methods != null)
		{
			MethodBuilder[] array = new MethodBuilder[global_methods.Length + 1];
			Array.Copy(global_methods, array, global_methods.Length);
			array[global_methods.Length] = mb;
			global_methods = array;
		}
		else
		{
			global_methods = new MethodBuilder[1];
			global_methods[0] = mb;
		}
	}

	/// <summary>Defines a global method given its name, attributes, return type, and parameter types.</summary>
	/// <returns>Returns the defined global method.</returns>
	/// <param name="name">The name of the method. <paramref name="name" /> cannot contain embedded nulls. </param>
	/// <param name="attributes">The attributes of the method. Must include <see cref="F:System.Reflection.MethodAttributes.Static" />. </param>
	/// <param name="returnType">The return type of the method. </param>
	/// <param name="parameterTypes">The types of the method's parameters. </param>
	/// <exception cref="T:System.ArgumentException">The method is not static. That is, <paramref name="attributes" /> does not include <see cref="F:System.Reflection.MethodAttributes.Static" />.-or- The length of <paramref name="name" /> is zero -or-An element in the <see cref="T:System.Type" /> array is null.</exception>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="name" /> is null. </exception>
	/// <exception cref="T:System.InvalidOperationException">
	///   <see cref="M:System.Reflection.Emit.ModuleBuilder.CreateGlobalFunctions" /> has been previously called. </exception>
	public MethodBuilder DefineGlobalMethod(string name, MethodAttributes attributes, Type returnType, Type[] parameterTypes)
	{
		return DefineGlobalMethod(name, attributes, CallingConventions.Standard, returnType, parameterTypes);
	}

	/// <summary>Defines a global method given its name, attributes, calling convention, return type, and parameter types.</summary>
	/// <returns>Returns the defined global method.</returns>
	/// <param name="name">The name of the method. <paramref name="name" /> cannot contain embedded nulls. </param>
	/// <param name="attributes">The attributes of the method. Must include <see cref="F:System.Reflection.MethodAttributes.Static" />.</param>
	/// <param name="callingConvention">The calling convention for the method. </param>
	/// <param name="returnType">The return type of the method. </param>
	/// <param name="parameterTypes">The types of the method's parameters. </param>
	/// <exception cref="T:System.ArgumentException">The method is not static. That is, <paramref name="attributes" /> does not include <see cref="F:System.Reflection.MethodAttributes.Static" />.-or-An element in the <see cref="T:System.Type" /> array is null.</exception>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="name" /> is null. </exception>
	/// <exception cref="T:System.InvalidOperationException">
	///   <see cref="M:System.Reflection.Emit.ModuleBuilder.CreateGlobalFunctions" /> has been previously called. </exception>
	public MethodBuilder DefineGlobalMethod(string name, MethodAttributes attributes, CallingConventions callingConvention, Type returnType, Type[] parameterTypes)
	{
		return DefineGlobalMethod(name, attributes, callingConvention, returnType, null, null, parameterTypes, null, null);
	}

	/// <summary>Defines a global method given its name, attributes, calling convention, return type, custom modifiers for the return type, parameter types, and custom modifiers for the parameter types.</summary>
	/// <returns>Returns the defined global method.</returns>
	/// <param name="name">The name of the method. <paramref name="name" /> cannot contain embedded null characters. </param>
	/// <param name="attributes">The attributes of the method. Must include <see cref="F:System.Reflection.MethodAttributes.Static" />.</param>
	/// <param name="callingConvention">The calling convention for the method. </param>
	/// <param name="returnType">The return type of the method. </param>
	/// <param name="requiredReturnTypeCustomModifiers">An array of types representing the required custom modifiers for the return type, such as <see cref="T:System.Runtime.CompilerServices.IsConst" /> or <see cref="T:System.Runtime.CompilerServices.IsBoxed" />. If the return type has no required custom modifiers, specify null. </param>
	/// <param name="optionalReturnTypeCustomModifiers">An array of types representing the optional custom modifiers for the return type, such as <see cref="T:System.Runtime.CompilerServices.IsConst" /> or <see cref="T:System.Runtime.CompilerServices.IsBoxed" />. If the return type has no optional custom modifiers, specify null. </param>
	/// <param name="parameterTypes">The types of the method's parameters. </param>
	/// <param name="requiredParameterTypeCustomModifiers">An array of arrays of types. Each array of types represents the required custom modifiers for the corresponding parameter of the global method. If a particular argument has no required custom modifiers, specify null instead of an array of types. If the global method has no arguments, or if none of the arguments have required custom modifiers, specify null instead of an array of arrays.</param>
	/// <param name="optionalParameterTypeCustomModifiers">An array of arrays of types. Each array of types represents the optional custom modifiers for the corresponding parameter. If a particular argument has no optional custom modifiers, specify null instead of an array of types. If the global method has no arguments, or if none of the arguments have optional custom modifiers, specify null instead of an array of arrays.</param>
	/// <exception cref="T:System.ArgumentException">The method is not static. That is, <paramref name="attributes" /> does not include <see cref="F:System.Reflection.MethodAttributes.Static" />.-or-An element in the <see cref="T:System.Type" /> array is null.</exception>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="name" /> is null. </exception>
	/// <exception cref="T:System.InvalidOperationException">The <see cref="M:System.Reflection.Emit.ModuleBuilder.CreateGlobalFunctions" /> method has been previously called. </exception>
	public MethodBuilder DefineGlobalMethod(string name, MethodAttributes attributes, CallingConventions callingConvention, Type returnType, Type[] requiredReturnTypeCustomModifiers, Type[] optionalReturnTypeCustomModifiers, Type[] parameterTypes, Type[][] requiredParameterTypeCustomModifiers, Type[][] optionalParameterTypeCustomModifiers)
	{
		if (name == null)
		{
			throw new ArgumentNullException("name");
		}
		if ((attributes & MethodAttributes.Static) == 0)
		{
			throw new ArgumentException("global methods must be static");
		}
		if (global_type_created != null)
		{
			throw new InvalidOperationException("global methods already created");
		}
		CreateGlobalType();
		MethodBuilder methodBuilder = global_type.DefineMethod(name, attributes, callingConvention, returnType, requiredReturnTypeCustomModifiers, optionalReturnTypeCustomModifiers, parameterTypes, requiredParameterTypeCustomModifiers, optionalParameterTypeCustomModifiers);
		addGlobalMethod(methodBuilder);
		return methodBuilder;
	}

	/// <summary>Defines a PInvoke method given its name, the name of the DLL in which the method is defined, the attributes of the method, the calling convention of the method, the return type of the method, the types of the parameters of the method, and the PInvoke flags.</summary>
	/// <returns>The defined PInvoke method.</returns>
	/// <param name="name">The name of the PInvoke method. <paramref name="name" /> cannot contain embedded nulls. </param>
	/// <param name="dllName">The name of the DLL in which the PInvoke method is defined. </param>
	/// <param name="attributes">The attributes of the method. </param>
	/// <param name="callingConvention">The method's calling convention. </param>
	/// <param name="returnType">The method's return type. </param>
	/// <param name="parameterTypes">The types of the method's parameters. </param>
	/// <param name="nativeCallConv">The native calling convention. </param>
	/// <param name="nativeCharSet">The method's native character set. </param>
	/// <exception cref="T:System.ArgumentException">The method is not static or if the containing type is an interface.-or- The method is abstract.-or- The method was previously defined. </exception>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="name" /> or <paramref name="dllName" /> is null. </exception>
	/// <exception cref="T:System.InvalidOperationException">The containing type has been previously created using <see cref="M:System.Reflection.Emit.TypeBuilder.CreateType" /></exception>
	public MethodBuilder DefinePInvokeMethod(string name, string dllName, MethodAttributes attributes, CallingConventions callingConvention, Type returnType, Type[] parameterTypes, CallingConvention nativeCallConv, CharSet nativeCharSet)
	{
		return DefinePInvokeMethod(name, dllName, name, attributes, callingConvention, returnType, parameterTypes, nativeCallConv, nativeCharSet);
	}

	/// <summary>Defines a PInvoke method given its name, the name of the DLL in which the method is defined, the attributes of the method, the calling convention of the method, the return type of the method, the types of the parameters of the method, and the PInvoke flags.</summary>
	/// <returns>The defined PInvoke method.</returns>
	/// <param name="name">The name of the PInvoke method. <paramref name="name" /> cannot contain embedded nulls. </param>
	/// <param name="dllName">The name of the DLL in which the PInvoke method is defined. </param>
	/// <param name="entryName">The name of the entry point in the DLL. </param>
	/// <param name="attributes">The attributes of the method. </param>
	/// <param name="callingConvention">The method's calling convention. </param>
	/// <param name="returnType">The method's return type. </param>
	/// <param name="parameterTypes">The types of the method's parameters. </param>
	/// <param name="nativeCallConv">The native calling convention. </param>
	/// <param name="nativeCharSet">The method's native character set. </param>
	/// <exception cref="T:System.ArgumentException">The method is not static or if the containing type is an interface or if the method is abstract of if the method was previously defined. </exception>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="name" /> or <paramref name="dllName" /> is null. </exception>
	/// <exception cref="T:System.InvalidOperationException">The containing type has been previously created using <see cref="M:System.Reflection.Emit.TypeBuilder.CreateType" /></exception>
	public MethodBuilder DefinePInvokeMethod(string name, string dllName, string entryName, MethodAttributes attributes, CallingConventions callingConvention, Type returnType, Type[] parameterTypes, CallingConvention nativeCallConv, CharSet nativeCharSet)
	{
		if (name == null)
		{
			throw new ArgumentNullException("name");
		}
		if ((attributes & MethodAttributes.Static) == 0)
		{
			throw new ArgumentException("global methods must be static");
		}
		if (global_type_created != null)
		{
			throw new InvalidOperationException("global methods already created");
		}
		CreateGlobalType();
		MethodBuilder methodBuilder = global_type.DefinePInvokeMethod(name, dllName, entryName, attributes, callingConvention, returnType, parameterTypes, nativeCallConv, nativeCharSet);
		addGlobalMethod(methodBuilder);
		return methodBuilder;
	}

	/// <summary>Constructs a TypeBuilder for a type with the specified name.</summary>
	/// <returns>Returns the created TypeBuilder.</returns>
	/// <param name="name">The full path of the type. <paramref name="name" /> cannot contain embedded nulls. </param>
	/// <exception cref="T:System.ArgumentException">A type with the given name exists in the parent assembly of this module.-or- Nested type attributes are set on a type that is not nested. </exception>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="name" /> is null. </exception>
	public TypeBuilder DefineType(string name)
	{
		return DefineType(name, TypeAttributes.NotPublic);
	}

	/// <summary>Constructs a TypeBuilder given the type name and the type attributes.</summary>
	/// <returns>Returns a TypeBuilder created with all of the requested attributes.</returns>
	/// <param name="name">The full path of the type. <paramref name="name" /> cannot contain embedded nulls. </param>
	/// <param name="attr">The attributes of the defined type. </param>
	/// <exception cref="T:System.ArgumentException">A type with the given name exists in the parent assembly of this module.-or- Nested type attributes are set on a type that is not nested. </exception>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="name" /> is null. </exception>
	public TypeBuilder DefineType(string name, TypeAttributes attr)
	{
		if ((attr & TypeAttributes.ClassSemanticsMask) != TypeAttributes.NotPublic)
		{
			return DefineType(name, attr, null, null);
		}
		return DefineType(name, attr, typeof(object), null);
	}

	/// <summary>Constructs a TypeBuilder given type name, its attributes, and the type that the defined type extends.</summary>
	/// <returns>Returns a TypeBuilder created with all of the requested attributes.</returns>
	/// <param name="name">The full path of the type. <paramref name="name" /> cannot contain embedded nulls. </param>
	/// <param name="attr">The attribute to be associated with the type. </param>
	/// <param name="parent">The Type that the defined type extends. </param>
	/// <exception cref="T:System.ArgumentException">A type with the given name exists in the parent assembly of this module.-or- Nested type attributes are set on a type that is not nested. </exception>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="name" /> is null. </exception>
	public TypeBuilder DefineType(string name, TypeAttributes attr, Type parent)
	{
		return DefineType(name, attr, parent, null);
	}

	private void AddType(TypeBuilder tb)
	{
		if (types != null)
		{
			if (types.Length == num_types)
			{
				TypeBuilder[] destinationArray = new TypeBuilder[types.Length * 2];
				Array.Copy(types, destinationArray, num_types);
				types = destinationArray;
			}
		}
		else
		{
			types = new TypeBuilder[1];
		}
		types[num_types] = tb;
		num_types++;
	}

	private TypeBuilder DefineType(string name, TypeAttributes attr, Type parent, Type[] interfaces, PackingSize packingSize, int typesize)
	{
		if (name_cache.ContainsKey(name))
		{
			throw new ArgumentException("Duplicate type name within an assembly.");
		}
		TypeBuilder typeBuilder = new TypeBuilder(this, name, attr, parent, interfaces, packingSize, typesize, null);
		AddType(typeBuilder);
		name_cache.Add(name, typeBuilder);
		return typeBuilder;
	}

	internal void RegisterTypeName(TypeBuilder tb, string name)
	{
		name_cache.Add(name, tb);
	}

	internal TypeBuilder GetRegisteredType(string name)
	{
		return (TypeBuilder)name_cache[name];
	}

	/// <summary>Constructs a TypeBuilder given the type name, attributes, the type that the defined type extends, and the interfaces that the defined type implements.</summary>
	/// <returns>Returns a TypeBuilder created with all of the requested attributes.</returns>
	/// <param name="name">The full path of the type. <paramref name="name" /> cannot contain embedded nulls. </param>
	/// <param name="attr">The attributes to be associated with the type. </param>
	/// <param name="parent">The type that the defined type extends. </param>
	/// <param name="interfaces">The list of interfaces that the type implements. </param>
	/// <exception cref="T:System.ArgumentException">A type with the given name exists in the parent assembly of this module.-or- Nested type attributes are set on a type that is not nested. </exception>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="name" /> is null. </exception>
	[ComVisible(true)]
	public TypeBuilder DefineType(string name, TypeAttributes attr, Type parent, Type[] interfaces)
	{
		return DefineType(name, attr, parent, interfaces, PackingSize.Unspecified, 0);
	}

	/// <summary>Constructs a TypeBuilder given the type name, the attributes, the type that the defined type extends, and the total size of the type.</summary>
	/// <returns>Returns a TypeBuilder object.</returns>
	/// <param name="name">The full path of the type. <paramref name="name" /> cannot contain embedded nulls. </param>
	/// <param name="attr">The attributes of the defined type. </param>
	/// <param name="parent">The Type that the defined type extends. </param>
	/// <param name="typesize">The total size of the type. </param>
	/// <exception cref="T:System.ArgumentException">A type with the given name exists in the parent assembly of this module.-or- Nested type attributes are set on a type that is not nested. </exception>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="name" /> is null. </exception>
	public TypeBuilder DefineType(string name, TypeAttributes attr, Type parent, int typesize)
	{
		return DefineType(name, attr, parent, null, PackingSize.Unspecified, 0);
	}

	/// <summary>Constructs a TypeBuilder given the type name, the attributes, the type that the defined type extends, and the packing size of the type.</summary>
	/// <returns>Returns a TypeBuilder object.</returns>
	/// <param name="name">The full path of the type. <paramref name="name" /> cannot contain embedded nulls. </param>
	/// <param name="attr">The attributes of the defined type. </param>
	/// <param name="parent">The Type that the defined type extends. </param>
	/// <param name="packsize">The packing size of the type. </param>
	/// <exception cref="T:System.ArgumentException">A type with the given name exists in the parent assembly of this module.-or- Nested type attributes are set on a type that is not nested. </exception>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="name" /> is null. </exception>
	public TypeBuilder DefineType(string name, TypeAttributes attr, Type parent, PackingSize packsize)
	{
		return DefineType(name, attr, parent, null, packsize, 0);
	}

	/// <summary>Constructs a TypeBuilder given the type name, attributes, the type that the defined type extends, the packing size of the defined type, and the total size of the defined type.</summary>
	/// <returns>Returns a TypeBuilder created with all of the requested attributes.</returns>
	/// <param name="name">The full path of the type. <paramref name="name" /> cannot contain embedded nulls. </param>
	/// <param name="attr">The attributes of the defined type. </param>
	/// <param name="parent">The type that the defined type extends. </param>
	/// <param name="packingSize">The packing size of the type. </param>
	/// <param name="typesize">The total size of the type. </param>
	/// <exception cref="T:System.ArgumentException">A type with the given name exists in the parent assembly of this module.-or- Nested type attributes are set on a type that is not nested. </exception>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="name" /> is null. </exception>
	public TypeBuilder DefineType(string name, TypeAttributes attr, Type parent, PackingSize packingSize, int typesize)
	{
		return DefineType(name, attr, parent, null, packingSize, typesize);
	}

	/// <summary>Returns the named method on an array class.</summary>
	/// <returns>The named method on an array class.</returns>
	/// <param name="arrayClass">An array class. </param>
	/// <param name="methodName">The name of a method on the array class. </param>
	/// <param name="callingConvention">The method's calling convention. </param>
	/// <param name="returnType">The return type of the method. </param>
	/// <param name="parameterTypes">The types of the method's parameters. </param>
	/// <exception cref="T:System.ArgumentException">
	///   <paramref name="arrayClass" /> is not an array. </exception>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="arrayClass" /> or <paramref name="methodName" /> is null. </exception>
	public MethodInfo GetArrayMethod(Type arrayClass, string methodName, CallingConventions callingConvention, Type returnType, Type[] parameterTypes)
	{
		return new MonoArrayMethod(arrayClass, methodName, callingConvention, returnType, parameterTypes);
	}

	/// <summary>Defines an enumeration type that is a value type with a single non-static field called <paramref name="value__" /> of the specified type.</summary>
	/// <returns>Returns the defined enumeration.</returns>
	/// <param name="name">The full path of the enumeration type. <paramref name="name" /> cannot contain embedded nulls. </param>
	/// <param name="visibility">The type attributes for the enumeration. The attributes are any bits defined by <see cref="F:System.Reflection.TypeAttributes.VisibilityMask" />. </param>
	/// <param name="underlyingType">The underlying type for the enumeration. This must be a built-in integer type. See .NET Framework Class Library Overview.</param>
	/// <exception cref="T:System.ArgumentException">Attributes other than visibility attributes are provided.-or- An enum with the given name exists in the parent assembly of this module.-or- When the visibility attributes are incorrect for the scope of the enum. For example, if <see cref="F:System.Reflection.TypeAttributes.NestedPublic" /> is specified as the <paramref name="visibility" /> but the enum is not a nested type. </exception>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="name" /> is null. </exception>
	public EnumBuilder DefineEnum(string name, TypeAttributes visibility, Type underlyingType)
	{
		if (name_cache.Contains(name))
		{
			throw new ArgumentException("Duplicate type name within an assembly.");
		}
		EnumBuilder enumBuilder = new EnumBuilder(this, name, visibility, underlyingType);
		TypeBuilder typeBuilder = enumBuilder.GetTypeBuilder();
		AddType(typeBuilder);
		name_cache.Add(name, typeBuilder);
		return enumBuilder;
	}

	/// <summary>Gets the named type defined in the module.</summary>
	/// <returns>The requested type. Returns null if the type is not found.</returns>
	/// <param name="className">The name of the <see cref="T:System.Type" /> to get. </param>
	/// <exception cref="T:System.ArgumentException">Length of <paramref name="className" /> is zero or if length of <paramref name="className" /> is greater than 1023. </exception>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="className" /> is null. </exception>
	/// <exception cref="T:System.Security.SecurityException">The requested <see cref="T:System.Type" /> is non-public and the caller does not have <see cref="T:System.Security.Permissions.ReflectionPermission" /> to reflect non-public objects outside the current assembly. </exception>
	/// <exception cref="T:System.Reflection.TargetInvocationException">A class initializer is invoked and throws an exception. </exception>
	/// <exception cref="T:System.TypeLoadException">An error is encountered while loading the <see cref="T:System.Type" />. </exception>
	[ComVisible(true)]
	public override Type GetType(string className)
	{
		return GetType(className, throwOnError: false, ignoreCase: false);
	}

	/// <summary>Gets the named type defined in the module optionally ignoring the case of the type name.</summary>
	/// <returns>The requested type. Returns null if the type is not found.</returns>
	/// <param name="className">The name of the <see cref="T:System.Type" /> to get. </param>
	/// <param name="ignoreCase">If true, the search is case-insensitive. If false, the search is case-sensitive. </param>
	/// <exception cref="T:System.ArgumentException">Length of <paramref name="className" /> is zero.-or- The length of <paramref name="className" /> is greater than 1023. </exception>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="className" /> is null. </exception>
	/// <exception cref="T:System.Security.SecurityException">The requested <see cref="T:System.Type" /> is non-public and the caller does not have <see cref="T:System.Security.Permissions.ReflectionPermission" /> to reflect non-public objects outside the current assembly. </exception>
	/// <exception cref="T:System.Reflection.TargetInvocationException">A class initializer is invoked and throws an exception. </exception>
	[ComVisible(true)]
	public override Type GetType(string className, bool ignoreCase)
	{
		return GetType(className, throwOnError: false, ignoreCase);
	}

	private TypeBuilder search_in_array(TypeBuilder[] arr, int validElementsInArray, string className)
	{
		for (int i = 0; i < validElementsInArray; i++)
		{
			if (string.Compare(className, arr[i].FullName, ignoreCase: true, CultureInfo.InvariantCulture) == 0)
			{
				return arr[i];
			}
		}
		return null;
	}

	private TypeBuilder search_nested_in_array(TypeBuilder[] arr, int validElementsInArray, string className)
	{
		for (int i = 0; i < validElementsInArray; i++)
		{
			if (string.Compare(className, arr[i].Name, ignoreCase: true, CultureInfo.InvariantCulture) == 0)
			{
				return arr[i];
			}
		}
		return null;
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	private static extern Type create_modified_type(TypeBuilder tb, string modifiers);

	private TypeBuilder GetMaybeNested(TypeBuilder t, string className)
	{
		int num = className.IndexOf('+');
		if (num < 0)
		{
			if (t.subtypes != null)
			{
				return search_nested_in_array(t.subtypes, t.subtypes.Length, className);
			}
			return null;
		}
		if (t.subtypes != null)
		{
			string className2 = className.Substring(0, num);
			string className3 = className.Substring(num + 1);
			TypeBuilder typeBuilder = search_nested_in_array(t.subtypes, t.subtypes.Length, className2);
			if (typeBuilder != null)
			{
				return GetMaybeNested(typeBuilder, className3);
			}
		}
		return null;
	}

	/// <summary>Gets the named type defined in the module optionally ignoring the case of the type name. Optionally throws an exception if the type is not found.</summary>
	/// <returns>A <see cref="T:System.Type" /> object representing the specified type, if the type is declared in this module; otherwise, null.</returns>
	/// <param name="className">The name of the <see cref="T:System.Type" /> to get. </param>
	/// <param name="throwOnError">true to throw an exception if the type cannot be found; false to return null. </param>
	/// <param name="ignoreCase">If true, the search is case-insensitive. If false, the search is case-sensitive. </param>
	/// <exception cref="T:System.ArgumentException">Length of <paramref name="className" /> is zero.-or- The length of <paramref name="className" /> is greater than 1023. </exception>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="className" /> is null. </exception>
	/// <exception cref="T:System.Security.SecurityException">The requested <see cref="T:System.Type" /> is non-public and the caller does not have <see cref="T:System.Security.Permissions.ReflectionPermission" /> to reflect non-public objects outside the current assembly. </exception>
	/// <exception cref="T:System.Reflection.TargetInvocationException">A class initializer is invoked and throws an exception. </exception>
	/// <exception cref="T:System.TypeLoadException">
	///   <paramref name="throwOnError" /> is true and the specified type is not found. </exception>
	[ComVisible(true)]
	public override Type GetType(string className, bool throwOnError, bool ignoreCase)
	{
		if (className == null)
		{
			throw new ArgumentNullException("className");
		}
		if (className.Length == 0)
		{
			throw new ArgumentException("className");
		}
		string message = className;
		TypeBuilder typeBuilder = null;
		if (types == null && throwOnError)
		{
			throw new TypeLoadException(className);
		}
		int num = className.IndexOfAny(type_modifiers);
		string text;
		if (num >= 0)
		{
			text = className.Substring(num);
			className = className.Substring(0, num);
		}
		else
		{
			text = null;
		}
		if (!ignoreCase)
		{
			typeBuilder = name_cache[className] as TypeBuilder;
		}
		else
		{
			num = className.IndexOf('+');
			if (num < 0)
			{
				if (types != null)
				{
					typeBuilder = search_in_array(types, num_types, className);
				}
			}
			else
			{
				string className2 = className.Substring(0, num);
				string className3 = className.Substring(num + 1);
				typeBuilder = search_in_array(types, num_types, className2);
				if (typeBuilder != null)
				{
					typeBuilder = GetMaybeNested(typeBuilder, className3);
				}
			}
		}
		if (typeBuilder == null && throwOnError)
		{
			throw new TypeLoadException(message);
		}
		if (typeBuilder != null && text != null)
		{
			Type type = create_modified_type(typeBuilder, text);
			typeBuilder = type as TypeBuilder;
			if (typeBuilder == null)
			{
				return type;
			}
		}
		if (typeBuilder != null && typeBuilder.is_created)
		{
			return typeBuilder.CreateType();
		}
		return typeBuilder;
	}

	internal int get_next_table_index(object obj, int table, bool inc)
	{
		if (table_indexes == null)
		{
			table_indexes = new int[64];
			for (int i = 0; i < 64; i++)
			{
				table_indexes[i] = 1;
			}
			table_indexes[2] = 2;
		}
		if (inc)
		{
			return table_indexes[table]++;
		}
		return table_indexes[table];
	}

	/// <summary>Set a custom attribute using a custom attribute builder.</summary>
	/// <param name="customBuilder">An instance of a helper class to define the custom attribute. </param>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="con" /> is null. </exception>
	public void SetCustomAttribute(CustomAttributeBuilder customBuilder)
	{
		if (cattrs != null)
		{
			CustomAttributeBuilder[] array = new CustomAttributeBuilder[cattrs.Length + 1];
			cattrs.CopyTo(array, 0);
			array[cattrs.Length] = customBuilder;
			cattrs = array;
		}
		else
		{
			cattrs = new CustomAttributeBuilder[1];
			cattrs[0] = customBuilder;
		}
	}

	/// <summary>Set a custom attribute using a specified custom attribute blob.</summary>
	/// <param name="con">The constructor for the custom attribute. </param>
	/// <param name="binaryAttribute">A byte blob representing the attributes. </param>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="con" /> or <paramref name="binaryAttribute" /> is null. </exception>
	[ComVisible(true)]
	public void SetCustomAttribute(ConstructorInfo con, byte[] binaryAttribute)
	{
		SetCustomAttribute(new CustomAttributeBuilder(con, binaryAttribute));
	}

	/// <summary>Returns the symbol writer associated with this dynamic module.</summary>
	/// <returns>Returns the symbol writer associated with this dynamic module.</returns>
	public ISymbolWriter GetSymWriter()
	{
		return symbolWriter;
	}

	/// <summary>Defines a document for source.</summary>
	/// <returns>An ISymbolDocumentWriter object representing the defined document.</returns>
	/// <param name="url">The URL for the document. </param>
	/// <param name="language">The GUID that identifies the document language. This can be <see cref="F:System.Guid.Empty" />. </param>
	/// <param name="languageVendor">The GUID that identifies the document language vendor. This can be <see cref="F:System.Guid.Empty" />. </param>
	/// <param name="documentType">The GUID that identifies the document type. This can be <see cref="F:System.Guid.Empty" />. </param>
	/// <exception cref="T:System.ArgumentException">
	///   <paramref name="url" /> is null. </exception>
	/// <exception cref="T:System.InvalidOperationException">This method is called on a dynamic module that is not a debug module. </exception>
	public ISymbolDocumentWriter DefineDocument(string url, Guid language, Guid languageVendor, Guid documentType)
	{
		if (symbolWriter != null)
		{
			return symbolWriter.DefineDocument(url, language, languageVendor, documentType);
		}
		return null;
	}

	/// <summary>Returns all the classes defined within this module.</summary>
	/// <returns>An array of type Type containing classes defined within the module that is reflected by this instance.</returns>
	/// <exception cref="T:System.Reflection.ReflectionTypeLoadException">One or more classes in a module could not be loaded. </exception>
	/// <exception cref="T:System.Security.SecurityException">The caller does not have the required permission. </exception>
	public override Type[] GetTypes()
	{
		if (types == null)
		{
			return Type.EmptyTypes;
		}
		int num = num_types;
		Type[] array = new Type[num];
		Array.Copy(types, array, num);
		for (int i = 0; i < array.Length; i++)
		{
			if (types[i].is_created)
			{
				array[i] = types[i].CreateType();
			}
		}
		return array;
	}

	/// <summary>Defines the named managed embedded resource with the given attributes that is to be stored in this module.</summary>
	/// <returns>Returns a resource writer for the defined resource.</returns>
	/// <param name="name">The name of the resource. <paramref name="name" /> cannot contain embedded nulls. </param>
	/// <param name="description">The description of the resource. </param>
	/// <param name="attribute">The resource attributes. </param>
	/// <exception cref="T:System.ArgumentException">Length of <paramref name="name" /> is zero. </exception>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="name" /> is null. </exception>
	/// <exception cref="T:System.InvalidOperationException">This module is transient.-or- The containing assembly is not persistable. </exception>
	public IResourceWriter DefineResource(string name, string description, ResourceAttributes attribute)
	{
		if (name == null)
		{
			throw new ArgumentNullException("name");
		}
		if (name == string.Empty)
		{
			throw new ArgumentException("name cannot be empty");
		}
		if (transient)
		{
			throw new InvalidOperationException("The module is transient");
		}
		if (!assemblyb.IsSave)
		{
			throw new InvalidOperationException("The assembly is transient");
		}
		ResourceWriter resourceWriter = new ResourceWriter(new MemoryStream());
		if (resource_writers == null)
		{
			resource_writers = new Hashtable();
		}
		resource_writers[name] = resourceWriter;
		if (resources != null)
		{
			MonoResource[] destinationArray = new MonoResource[resources.Length + 1];
			Array.Copy(resources, destinationArray, resources.Length);
			resources = destinationArray;
		}
		else
		{
			resources = new MonoResource[1];
		}
		int num = resources.Length - 1;
		resources[num].name = name;
		resources[num].attrs = attribute;
		return resourceWriter;
	}

	/// <summary>Defines the named managed embedded resource to be stored in this module.</summary>
	/// <returns>Returns a resource writer for the defined resource.</returns>
	/// <param name="name">The name of the resource. <paramref name="name" /> cannot contain embedded nulls. </param>
	/// <param name="description">The description of the resource. </param>
	/// <exception cref="T:System.ArgumentException">Length of <paramref name="name" /> is zero. </exception>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="name" /> is null. </exception>
	/// <exception cref="T:System.InvalidOperationException">This module is transient.-or- The containing assembly is not persistable. </exception>
	public IResourceWriter DefineResource(string name, string description)
	{
		return DefineResource(name, description, ResourceAttributes.Public);
	}

	/// <summary>Defines an unmanaged embedded resource given an opaque blob of bytes.</summary>
	/// <param name="resource">An opaque blob that represents an unmanaged resource </param>
	/// <exception cref="T:System.ArgumentException">An unmanaged resource has already been defined in the module's assembly. </exception>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="resource" /> is null. </exception>
	/// <PermissionSet>
	///   <IPermission class="System.Security.Permissions.FileIOPermission, mscorlib, Version=2.0.3600.0, Culture=neutral, PublicKeyToken=b77a5c561934e089" version="1" Unrestricted="true" />
	/// </PermissionSet>
	[MonoTODO]
	public void DefineUnmanagedResource(byte[] resource)
	{
		if (resource == null)
		{
			throw new ArgumentNullException("resource");
		}
		throw new NotImplementedException();
	}

	/// <summary>Defines an unmanaged resource given the name of Win32 resource file.</summary>
	/// <param name="resourceFileName">The name of the unmanaged resource file </param>
	/// <exception cref="T:System.ArgumentException">An unmanaged resource has already been defined in the module's assembly.-or- <paramref name="resourceFileName" /> is the empty string (""). </exception>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="resourceFileName" /> is null. </exception>
	/// <exception cref="T:System.IO.FileNotFoundException">
	///   <paramref name="resourceFileName" /> is not found -or- <paramref name="resourceFileName" /> is a directory </exception>
	/// <PermissionSet>
	///   <IPermission class="System.Security.Permissions.FileIOPermission, mscorlib, Version=2.0.3600.0, Culture=neutral, PublicKeyToken=b77a5c561934e089" version="1" Unrestricted="true" />
	/// </PermissionSet>
	[MonoTODO]
	public void DefineUnmanagedResource(string resourceFileName)
	{
		if (resourceFileName == null)
		{
			throw new ArgumentNullException("resourceFileName");
		}
		if (resourceFileName == string.Empty)
		{
			throw new ArgumentException("resourceFileName");
		}
		if (!File.Exists(resourceFileName) || Directory.Exists(resourceFileName))
		{
			throw new FileNotFoundException("File '" + resourceFileName + "' does not exists or is a directory.");
		}
		throw new NotImplementedException();
	}

	/// <summary>Defines a manifest resource blob to be embedded in the dynamic assembly.</summary>
	/// <param name="name">The case-sensitive name for the resource.</param>
	/// <param name="stream">A stream that contains the bytes for the resource.</param>
	/// <param name="attribute">A <see cref="T:System.Reflection.ResourceAttributes" /> value that specifies whether the resource is public or private.</param>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="name" /> is null.-or-<paramref name="stream" /> is null.</exception>
	/// <exception cref="T:System.ArgumentException">
	///   <paramref name="name" /> is a zero-length string.</exception>
	/// <exception cref="T:System.InvalidOperationException">The dynamic assembly that contains the current module is transient; that is, no file name was specified when <see cref="M:System.Reflection.Emit.AssemblyBuilder.DefineDynamicModule(System.String,System.String)" /> was called.</exception>
	public void DefineManifestResource(string name, Stream stream, ResourceAttributes attribute)
	{
		if (name == null)
		{
			throw new ArgumentNullException("name");
		}
		if (name == string.Empty)
		{
			throw new ArgumentException("name cannot be empty");
		}
		if (stream == null)
		{
			throw new ArgumentNullException("stream");
		}
		if (transient)
		{
			throw new InvalidOperationException("The module is transient");
		}
		if (!assemblyb.IsSave)
		{
			throw new InvalidOperationException("The assembly is transient");
		}
		if (resources != null)
		{
			MonoResource[] destinationArray = new MonoResource[resources.Length + 1];
			Array.Copy(resources, destinationArray, resources.Length);
			resources = destinationArray;
		}
		else
		{
			resources = new MonoResource[1];
		}
		int num = resources.Length - 1;
		resources[num].name = name;
		resources[num].attrs = attribute;
		resources[num].stream = stream;
	}

	/// <summary>This method does nothing.</summary>
	/// <param name="name">The name of the custom attribute </param>
	/// <param name="data">An opaque blob of bytes that represents the value of the custom attribute. </param>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="url" /> is null. </exception>
	[MonoTODO]
	public void SetSymCustomAttribute(string name, byte[] data)
	{
		throw new NotImplementedException();
	}

	/// <summary>Sets the user entry point.</summary>
	/// <param name="entryPoint">The user entry point. </param>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="entryPoint" /> is null. </exception>
	/// <exception cref="T:System.InvalidOperationException">This method is called on a dynamic module that is not a debug module.-or- <paramref name="entryPoint" /> is not contained in this dynamic module. </exception>
	[MonoTODO]
	public void SetUserEntryPoint(MethodInfo entryPoint)
	{
		if (entryPoint == null)
		{
			throw new ArgumentNullException("entryPoint");
		}
		if (entryPoint.DeclaringType.Module != this)
		{
			throw new InvalidOperationException("entryPoint is not contained in this module");
		}
		throw new NotImplementedException();
	}

	/// <summary>Returns the token used to identify the specified method within this module.</summary>
	/// <returns>Returns the token used to identify the method represented by method within this module.</returns>
	/// <param name="method">A MethodToken object representing the method to get a token for. </param>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="method" /> is null. </exception>
	/// <exception cref="T:System.InvalidOperationException">The declaring type for the method is not in this module. </exception>
	public MethodToken GetMethodToken(MethodInfo method)
	{
		if (method == null)
		{
			throw new ArgumentNullException("method");
		}
		if (method.DeclaringType.Module != this)
		{
			throw new InvalidOperationException("The method is not in this module");
		}
		return new MethodToken(GetToken(method));
	}

	/// <summary>Returns the token for the named method on an array class.</summary>
	/// <returns>The token for the named method on an array class.</returns>
	/// <param name="arrayClass">The Type object for the array. </param>
	/// <param name="methodName">A string containing the name of the method. </param>
	/// <param name="callingConvention">The calling convention for the method. </param>
	/// <param name="returnType">The return type of the method. </param>
	/// <param name="parameterTypes">The types of the parameters of the method. </param>
	/// <exception cref="T:System.ArgumentException">
	///   <paramref name="arrayClass" /> is not an array.-or- Length of <paramref name="methodName" /> is zero. </exception>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="arrayClass" /> or <paramref name="methodName" /> is null. </exception>
	public MethodToken GetArrayMethodToken(Type arrayClass, string methodName, CallingConventions callingConvention, Type returnType, Type[] parameterTypes)
	{
		return GetMethodToken(GetArrayMethod(arrayClass, methodName, callingConvention, returnType, parameterTypes));
	}

	/// <summary>Returns the token used to identify the specified constructor within this module.</summary>
	/// <returns>Returns the token used to identify the constructor represented by <paramref name="con" /> within this module.</returns>
	/// <param name="con">A ConstructorInfo object representing the constructor to get a token for. </param>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="con" /> is null. </exception>
	[ComVisible(true)]
	public MethodToken GetConstructorToken(ConstructorInfo con)
	{
		if (con == null)
		{
			throw new ArgumentNullException("con");
		}
		return new MethodToken(GetToken(con));
	}

	/// <summary>Returns the token used to identify the specified field within this module.</summary>
	/// <returns>Returns the token used to identify the field represented by <paramref name="con" /> within this module.</returns>
	/// <param name="field">A FieldInfo object representing the field to get a token for. </param>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="con" /> is null. </exception>
	public FieldToken GetFieldToken(FieldInfo field)
	{
		if (field == null)
		{
			throw new ArgumentNullException("field");
		}
		if (field.DeclaringType.Module != this)
		{
			throw new InvalidOperationException("The method is not in this module");
		}
		return new FieldToken(GetToken(field));
	}

	/// <summary>Defines a signature token specified by the character array and signature length.</summary>
	/// <returns>A SignatureToken for the defined signature.</returns>
	/// <param name="sigBytes">The signature blob. </param>
	/// <param name="sigLength">The length of the signature blob. </param>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="sigBytes" /> is null. </exception>
	[MonoTODO]
	public SignatureToken GetSignatureToken(byte[] sigBytes, int sigLength)
	{
		throw new NotImplementedException();
	}

	/// <summary>Defines a signature token using the given SignatureHelper object.</summary>
	/// <returns>A SignatureToken for the defined signature.</returns>
	/// <param name="sigHelper">A reference to a SignatureHelper. </param>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="sigHelper" /> is null. </exception>
	public SignatureToken GetSignatureToken(SignatureHelper sigHelper)
	{
		if (sigHelper == null)
		{
			throw new ArgumentNullException("sigHelper");
		}
		return new SignatureToken(GetToken(sigHelper));
	}

	/// <summary>Returns the token of the given string in the module’s constant pool.</summary>
	/// <returns>Returns the StringToken of the string added to the constant pool.</returns>
	/// <param name="str">The string to add to the module's constant pool. </param>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="str" /> is null. </exception>
	public StringToken GetStringConstant(string str)
	{
		if (str == null)
		{
			throw new ArgumentNullException("str");
		}
		return new StringToken(GetToken(str));
	}

	/// <summary>Returns the token used to identify the specified type within this module.</summary>
	/// <returns>Returns the TypeToken used to identify the given type within this module.</returns>
	/// <param name="type">The type object that represents the class type. </param>
	/// <exception cref="T:System.ArgumentException">
	///   <paramref name="type" /> is a ByRef type. </exception>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="type" /> is null. </exception>
	/// <exception cref="T:System.InvalidOperationException">A non-transient module that references a transient module. </exception>
	public TypeToken GetTypeToken(Type type)
	{
		if (type == null)
		{
			throw new ArgumentNullException("type");
		}
		if (type.IsByRef)
		{
			throw new ArgumentException("type can't be a byref type", "type");
		}
		if (!IsTransient() && type.Module is ModuleBuilder && ((ModuleBuilder)type.Module).IsTransient())
		{
			throw new InvalidOperationException("a non-transient module can't reference a transient module");
		}
		return new TypeToken(GetToken(type));
	}

	/// <summary>Returns the token used to identify the type given its name.</summary>
	/// <returns>Returns the TypeToken used to identify the type given by name within this module.</returns>
	/// <param name="name">A string representing the name of the class, including the namespace. </param>
	/// <exception cref="T:System.ArgumentException">
	///   <paramref name="name" /> is the empty string ("").-or-<paramref name="name" /> represents a ByRef type. </exception>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="name" /> is null. -or-The type specified by <paramref name="name" /> could not be found.</exception>
	/// <exception cref="T:System.InvalidOperationException">This is a non-transient module that references a transient module. </exception>
	public TypeToken GetTypeToken(string name)
	{
		return GetTypeToken(GetType(name));
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	private static extern int getUSIndex(ModuleBuilder mb, string str);

	[MethodImpl(MethodImplOptions.InternalCall)]
	private static extern int getToken(ModuleBuilder mb, object obj);

	[MethodImpl(MethodImplOptions.InternalCall)]
	private static extern int getMethodToken(ModuleBuilder mb, MethodInfo method, Type[] opt_param_types);

	internal int GetToken(string str)
	{
		if (us_string_cache.Contains(str))
		{
			return (int)us_string_cache[str];
		}
		int uSIndex = getUSIndex(this, str);
		us_string_cache[str] = uSIndex;
		return uSIndex;
	}

	internal int GetToken(MemberInfo member)
	{
		return getToken(this, member);
	}

	internal int GetToken(MethodInfo method, Type[] opt_param_types)
	{
		return getMethodToken(this, method, opt_param_types);
	}

	internal int GetToken(SignatureHelper helper)
	{
		return getToken(this, helper);
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	internal extern void RegisterToken(object obj, int token);

	internal TokenGenerator GetTokenGenerator()
	{
		if (token_gen == null)
		{
			token_gen = new ModuleBuilderTokenGenerator(this);
		}
		return token_gen;
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	private static extern void build_metadata(ModuleBuilder mb);

	[MethodImpl(MethodImplOptions.InternalCall)]
	private extern void WriteToFile(IntPtr handle);

	internal void Save()
	{
		if (transient && !is_main)
		{
			return;
		}
		if (types != null)
		{
			for (int i = 0; i < num_types; i++)
			{
				if (!types[i].is_created)
				{
					throw new NotSupportedException("Type '" + types[i].FullName + "' was not completed.");
				}
			}
		}
		if (global_type != null && global_type_created == null)
		{
			global_type_created = global_type.CreateType();
		}
		if (resources != null)
		{
			for (int j = 0; j < resources.Length; j++)
			{
				if (resource_writers != null && resource_writers[resources[j].name] is IResourceWriter resourceWriter)
				{
					ResourceWriter resourceWriter2 = (ResourceWriter)resourceWriter;
					resourceWriter2.Generate();
					MemoryStream memoryStream = (MemoryStream)resourceWriter2.Stream;
					resources[j].data = new byte[memoryStream.Length];
					memoryStream.Seek(0L, SeekOrigin.Begin);
					memoryStream.Read(resources[j].data, 0, (int)memoryStream.Length);
					continue;
				}
				Stream stream = resources[j].stream;
				if (stream != null)
				{
					try
					{
						long length = stream.Length;
						resources[j].data = new byte[length];
						stream.Seek(0L, SeekOrigin.Begin);
						stream.Read(resources[j].data, 0, (int)length);
					}
					catch
					{
					}
				}
			}
		}
		build_metadata(this);
		string text = fqname;
		if (assemblyb.AssemblyDir != null)
		{
			text = Path.Combine(assemblyb.AssemblyDir, text);
		}
		try
		{
			File.Delete(text);
		}
		catch
		{
		}
		using (FileStream fileStream = new FileStream(text, FileMode.Create, FileAccess.Write))
		{
			WriteToFile(fileStream.Handle);
		}
		File.SetAttributes(text, (FileAttributes)int.MinValue);
		if (types != null && symbolWriter != null)
		{
			for (int k = 0; k < num_types; k++)
			{
				types[k].GenerateDebugInfo(symbolWriter);
			}
			symbolWriter.Close();
		}
	}

	internal void CreateGlobalType()
	{
		if (global_type == null)
		{
			global_type = new TypeBuilder(this, TypeAttributes.NotPublic, 1);
		}
	}

	internal override Guid GetModuleVersionId()
	{
		return new Guid(guid);
	}

	internal static Guid Mono_GetGuid(ModuleBuilder mb)
	{
		return mb.GetModuleVersionId();
	}
}
