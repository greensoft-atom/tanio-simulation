using UnityEngine;

public class ParrotMovement : MonoBehaviour
{
	private AllReferencesManager localReferencesManager;

	private Transform thisTr;

	private void Awake()
	{
		thisTr = GetComponent<Transform>();
		localReferencesManager = thisTr.parent.parent.parent.parent.parent.GetComponent<AllReferencesManager>();
	}

	private void LateUpdate()
	{
		thisTr.rotation = Quaternion.LookRotation(localReferencesManager.rotateTr.forward, Vector3.up);
	}
}
