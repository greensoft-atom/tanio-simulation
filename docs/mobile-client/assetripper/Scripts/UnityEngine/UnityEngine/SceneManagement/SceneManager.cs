using System;
using System.Diagnostics;
using System.Runtime.CompilerServices;
using System.Threading;
using UnityEngine.Events;
using UnityEngine.Internal;
using UnityEngine.Scripting;

namespace UnityEngine.SceneManagement;

[RequiredByNativeCode]
public class SceneManager
{
	[DebuggerBrowsable(DebuggerBrowsableState.Never)]
	private static UnityAction<Scene, LoadSceneMode> sceneLoaded__BackingField;

	[DebuggerBrowsable(DebuggerBrowsableState.Never)]
	private static UnityAction<Scene> sceneUnloaded__BackingField;

	[DebuggerBrowsable(DebuggerBrowsableState.Never)]
	private static UnityAction<Scene, Scene> activeSceneChanged__BackingField;

	public static extern int sceneCount
	{
		[MethodImpl(MethodImplOptions.InternalCall)]
		[GeneratedByOldBindingsGenerator]
		get;
	}

	public static extern int sceneCountInBuildSettings
	{
		[MethodImpl(MethodImplOptions.InternalCall)]
		[GeneratedByOldBindingsGenerator]
		get;
	}

	public static event UnityAction<Scene, LoadSceneMode> sceneLoaded
	{
		add
		{
			UnityAction<Scene, LoadSceneMode> unityAction = sceneLoaded__BackingField;
			UnityAction<Scene, LoadSceneMode> unityAction2;
			do
			{
				unityAction2 = unityAction;
				unityAction = Interlocked.CompareExchange(ref sceneLoaded__BackingField, (UnityAction<Scene, LoadSceneMode>)Delegate.Combine(unityAction2, value), unityAction);
			}
			while ((object)unityAction != unityAction2);
		}
		remove
		{
			UnityAction<Scene, LoadSceneMode> unityAction = sceneLoaded__BackingField;
			UnityAction<Scene, LoadSceneMode> unityAction2;
			do
			{
				unityAction2 = unityAction;
				unityAction = Interlocked.CompareExchange(ref sceneLoaded__BackingField, (UnityAction<Scene, LoadSceneMode>)Delegate.Remove(unityAction2, value), unityAction);
			}
			while ((object)unityAction != unityAction2);
		}
	}

	public static event UnityAction<Scene> sceneUnloaded
	{
		add
		{
			UnityAction<Scene> unityAction = sceneUnloaded__BackingField;
			UnityAction<Scene> unityAction2;
			do
			{
				unityAction2 = unityAction;
				unityAction = Interlocked.CompareExchange(ref sceneUnloaded__BackingField, (UnityAction<Scene>)Delegate.Combine(unityAction2, value), unityAction);
			}
			while ((object)unityAction != unityAction2);
		}
		remove
		{
			UnityAction<Scene> unityAction = sceneUnloaded__BackingField;
			UnityAction<Scene> unityAction2;
			do
			{
				unityAction2 = unityAction;
				unityAction = Interlocked.CompareExchange(ref sceneUnloaded__BackingField, (UnityAction<Scene>)Delegate.Remove(unityAction2, value), unityAction);
			}
			while ((object)unityAction != unityAction2);
		}
	}

	public static event UnityAction<Scene, Scene> activeSceneChanged
	{
		add
		{
			UnityAction<Scene, Scene> unityAction = activeSceneChanged__BackingField;
			UnityAction<Scene, Scene> unityAction2;
			do
			{
				unityAction2 = unityAction;
				unityAction = Interlocked.CompareExchange(ref activeSceneChanged__BackingField, (UnityAction<Scene, Scene>)Delegate.Combine(unityAction2, value), unityAction);
			}
			while ((object)unityAction != unityAction2);
		}
		remove
		{
			UnityAction<Scene, Scene> unityAction = activeSceneChanged__BackingField;
			UnityAction<Scene, Scene> unityAction2;
			do
			{
				unityAction2 = unityAction;
				unityAction = Interlocked.CompareExchange(ref activeSceneChanged__BackingField, (UnityAction<Scene, Scene>)Delegate.Remove(unityAction2, value), unityAction);
			}
			while ((object)unityAction != unityAction2);
		}
	}

	public static Scene GetActiveScene()
	{
		INTERNAL_CALL_GetActiveScene(out var value);
		return value;
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern void INTERNAL_CALL_GetActiveScene(out Scene value);

	public static bool SetActiveScene(Scene scene)
	{
		return INTERNAL_CALL_SetActiveScene(ref scene);
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern bool INTERNAL_CALL_SetActiveScene(ref Scene scene);

	public static Scene GetSceneByPath(string scenePath)
	{
		INTERNAL_CALL_GetSceneByPath(scenePath, out var value);
		return value;
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern void INTERNAL_CALL_GetSceneByPath(string scenePath, out Scene value);

	public static Scene GetSceneByName(string name)
	{
		INTERNAL_CALL_GetSceneByName(name, out var value);
		return value;
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern void INTERNAL_CALL_GetSceneByName(string name, out Scene value);

	public static Scene GetSceneByBuildIndex(int buildIndex)
	{
		INTERNAL_CALL_GetSceneByBuildIndex(buildIndex, out var value);
		return value;
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern void INTERNAL_CALL_GetSceneByBuildIndex(int buildIndex, out Scene value);

	public static Scene GetSceneAt(int index)
	{
		INTERNAL_CALL_GetSceneAt(index, out var value);
		return value;
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern void INTERNAL_CALL_GetSceneAt(int index, out Scene value);

	[Obsolete("Use SceneManager.sceneCount and SceneManager.GetSceneAt(int index) to loop the all scenes instead.")]
	public static Scene[] GetAllScenes()
	{
		Scene[] array = new Scene[sceneCount];
		for (int i = 0; i < sceneCount; i++)
		{
			ref Scene reference = ref array[i];
			reference = GetSceneAt(i);
		}
		return array;
	}

	[ExcludeFromDocs]
	public static void LoadScene(string sceneName)
	{
		LoadSceneMode mode = LoadSceneMode.Single;
		LoadScene(sceneName, mode);
	}

	public static void LoadScene(string sceneName, [DefaultValue("LoadSceneMode.Single")] LoadSceneMode mode)
	{
		LoadSceneAsyncNameIndexInternal(sceneName, -1, mode == LoadSceneMode.Additive, mustCompleteNextFrame: true);
	}

	[ExcludeFromDocs]
	public static void LoadScene(int sceneBuildIndex)
	{
		LoadSceneMode mode = LoadSceneMode.Single;
		LoadScene(sceneBuildIndex, mode);
	}

	public static void LoadScene(int sceneBuildIndex, [DefaultValue("LoadSceneMode.Single")] LoadSceneMode mode)
	{
		LoadSceneAsyncNameIndexInternal(null, sceneBuildIndex, mode == LoadSceneMode.Additive, mustCompleteNextFrame: true);
	}

	[ExcludeFromDocs]
	public static AsyncOperation LoadSceneAsync(string sceneName)
	{
		LoadSceneMode mode = LoadSceneMode.Single;
		return LoadSceneAsync(sceneName, mode);
	}

	public static AsyncOperation LoadSceneAsync(string sceneName, [DefaultValue("LoadSceneMode.Single")] LoadSceneMode mode)
	{
		return LoadSceneAsyncNameIndexInternal(sceneName, -1, mode == LoadSceneMode.Additive, mustCompleteNextFrame: false);
	}

	[ExcludeFromDocs]
	public static AsyncOperation LoadSceneAsync(int sceneBuildIndex)
	{
		LoadSceneMode mode = LoadSceneMode.Single;
		return LoadSceneAsync(sceneBuildIndex, mode);
	}

	public static AsyncOperation LoadSceneAsync(int sceneBuildIndex, [DefaultValue("LoadSceneMode.Single")] LoadSceneMode mode)
	{
		return LoadSceneAsyncNameIndexInternal(null, sceneBuildIndex, mode == LoadSceneMode.Additive, mustCompleteNextFrame: false);
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern AsyncOperation LoadSceneAsyncNameIndexInternal(string sceneName, int sceneBuildIndex, bool isAdditive, bool mustCompleteNextFrame);

	public static Scene CreateScene(string sceneName)
	{
		INTERNAL_CALL_CreateScene(sceneName, out var value);
		return value;
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern void INTERNAL_CALL_CreateScene(string sceneName, out Scene value);

	[Obsolete("Use SceneManager.UnloadSceneAsync. This function is not safe to use during triggers and under other circumstances. See Scripting reference for more details.")]
	public static bool UnloadScene(Scene scene)
	{
		return UnloadSceneInternal(scene);
	}

	private static bool UnloadSceneInternal(Scene scene)
	{
		return INTERNAL_CALL_UnloadSceneInternal(ref scene);
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern bool INTERNAL_CALL_UnloadSceneInternal(ref Scene scene);

	[Obsolete("Use SceneManager.UnloadSceneAsync. This function is not safe to use during triggers and under other circumstances. See Scripting reference for more details.")]
	public static bool UnloadScene(int sceneBuildIndex)
	{
		UnloadSceneNameIndexInternal("", sceneBuildIndex, immediately: true, out var outSuccess);
		return outSuccess;
	}

	[Obsolete("Use SceneManager.UnloadSceneAsync. This function is not safe to use during triggers and under other circumstances. See Scripting reference for more details.")]
	public static bool UnloadScene(string sceneName)
	{
		UnloadSceneNameIndexInternal(sceneName, -1, immediately: true, out var outSuccess);
		return outSuccess;
	}

	public static AsyncOperation UnloadSceneAsync(int sceneBuildIndex)
	{
		bool outSuccess;
		return UnloadSceneNameIndexInternal("", sceneBuildIndex, immediately: false, out outSuccess);
	}

	public static AsyncOperation UnloadSceneAsync(string sceneName)
	{
		bool outSuccess;
		return UnloadSceneNameIndexInternal(sceneName, -1, immediately: false, out outSuccess);
	}

	public static AsyncOperation UnloadSceneAsync(Scene scene)
	{
		return UnloadSceneAsyncInternal(scene);
	}

	private static AsyncOperation UnloadSceneAsyncInternal(Scene scene)
	{
		return INTERNAL_CALL_UnloadSceneAsyncInternal(ref scene);
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern AsyncOperation INTERNAL_CALL_UnloadSceneAsyncInternal(ref Scene scene);

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern AsyncOperation UnloadSceneNameIndexInternal(string sceneName, int sceneBuildIndex, bool immediately, out bool outSuccess);

	public static void MergeScenes(Scene sourceScene, Scene destinationScene)
	{
		INTERNAL_CALL_MergeScenes(ref sourceScene, ref destinationScene);
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern void INTERNAL_CALL_MergeScenes(ref Scene sourceScene, ref Scene destinationScene);

	public static void MoveGameObjectToScene(GameObject go, Scene scene)
	{
		INTERNAL_CALL_MoveGameObjectToScene(go, ref scene);
	}

	[MethodImpl(MethodImplOptions.InternalCall)]
	[GeneratedByOldBindingsGenerator]
	private static extern void INTERNAL_CALL_MoveGameObjectToScene(GameObject go, ref Scene scene);

	[RequiredByNativeCode]
	private static void Internal_SceneLoaded(Scene scene, LoadSceneMode mode)
	{
		if (sceneLoaded__BackingField != null)
		{
			sceneLoaded__BackingField(scene, mode);
		}
	}

	[RequiredByNativeCode]
	private static void Internal_SceneUnloaded(Scene scene)
	{
		if (sceneUnloaded__BackingField != null)
		{
			sceneUnloaded__BackingField(scene);
		}
	}

	[RequiredByNativeCode]
	private static void Internal_ActiveSceneChanged(Scene previousActiveScene, Scene newActiveScene)
	{
		if (activeSceneChanged__BackingField != null)
		{
			activeSceneChanged__BackingField(previousActiveScene, newActiveScene);
		}
	}
}
